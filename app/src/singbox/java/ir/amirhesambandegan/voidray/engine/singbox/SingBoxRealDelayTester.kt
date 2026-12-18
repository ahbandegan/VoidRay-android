package ir.amirhesambandegan.voidray.engine.singbox

import android.content.Context
import android.net.Network
import io.nekohasekai.libbox.CommandServer
import io.nekohasekai.libbox.CommandServerHandler
import io.nekohasekai.libbox.Libbox
import io.nekohasekai.libbox.OverrideOptions
import io.nekohasekai.libbox.SystemProxyStatus
import ir.amirhesambandegan.voidray.BuildConfig
import ir.amirhesambandegan.voidray.core.util.VoidRayLogger
import ir.amirhesambandegan.voidray.data.mapper.UniversalConfigBuilder
import ir.amirhesambandegan.voidray.domain.model.AppSettings
import ir.amirhesambandegan.voidray.domain.model.PingResult
import ir.amirhesambandegan.voidray.domain.model.ServerProfile
import ir.amirhesambandegan.voidray.engine.api.RealDelayTester
import ir.amirhesambandegan.voidray.engine.api.TunConfiguration
import ir.amirhesambandegan.voidray.engine.api.VpnPlatformBridge
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import java.io.BufferedInputStream
import java.io.InputStream
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.Socket
import java.net.URI
import javax.net.ssl.SNIHostName
import javax.net.ssl.SSLSocket
import javax.net.ssl.SSLSocketFactory

/**
 * Measures true end-to-end proxy latency (real HTTP 204 round-trip through the actual proxy protocol)
 * using a temporary TUN-less `libbox` core with dedicated loopback `mixed` proxy inbounds.
 */
class SingBoxRealDelayTester(
    private val context: Context,
    private val configBuilder: UniversalConfigBuilder,
) : RealDelayTester {

    private val testMutex = Mutex()

    override suspend fun measureRealDelay(
        profile: ServerProfile,
        settings: AppSettings,
        testUrl: String,
        timeoutMs: Int,
    ): PingResult {
        return measureAllRealDelays(listOf(profile), settings, testUrl, timeoutMs)
            .firstOrNull()
            ?: PingResult(
                profileId = profile.id,
                latencyMs = -1L,
                isReachable = false,
                errorMessage = "Ping failed",
            )
    }

    override suspend fun measureAllRealDelays(
        profiles: List<ServerProfile>,
        settings: AppSettings,
        testUrl: String,
        timeoutMs: Int,
    ): List<PingResult> = testMutex.withLock {
        if (profiles.isEmpty()) return@withLock emptyList()

        withContext(Dispatchers.IO) {
            runCatching { SingBoxEngine.ensureLibboxSetup(context) }
                .onFailure { t ->
                    VoidRayLogger.e(TAG, "libbox setup failed before real ping", t)
                    return@withContext profiles.map { p ->
                        PingResult(p.id, -1L, false, "Core init failed: ${t.message}")
                    }
                }

            val failuresById = LinkedHashMap<String, PingResult>()
            val validTargets = mutableListOf<Pair<ServerProfile, Int>>()

            // Pre-validate each profile individually so one bad config never breaks the whole batch.
            for (profile in profiles) {
                val port = allocateFreeLoopbackPort()
                if (port == null) {
                    failuresById[profile.id] = PingResult(profile.id, -1L, false, "No free local port")
                    continue
                }
                val (singleJson, singleMap) = configBuilder.buildSingBoxPingJson(
                    targets = listOf(profile to port),
                    settings = settings,
                )
                if (singleMap.isEmpty()) {
                    failuresById[profile.id] = PingResult(profile.id, -1L, false, "Unsupported config format")
                    continue
                }
                val valid = runCatching { Libbox.checkConfig(singleJson) }.isSuccess
                if (!valid) {
                    VoidRayLogger.w(TAG, "Skipping invalid profile '${profile.name}' during real ping")
                    failuresById[profile.id] = PingResult(profile.id, -1L, false, "Invalid sing-box config")
                    continue
                }
                validTargets.add(profile to port)
            }

            if (validTargets.isEmpty()) {
                return@withContext profiles.map { p ->
                    failuresById[p.id] ?: PingResult(p.id, -1L, false, "Invalid config")
                }
            }

            val (batchJson, activePorts) = configBuilder.buildSingBoxPingJson(
                targets = validTargets,
                settings = settings,
            )

            var server: CommandServer? = null
            var platformInterface: SingBoxPlatformInterface? = null
            val resultsById = LinkedHashMap<String, PingResult>(failuresById)

            try {
                val headlessPlatform = HeadlessPingPlatformBridge(context.applicationContext)
                platformInterface = SingBoxPlatformInterface(
                    platform = headlessPlatform,
                    settings = settings,
                    appPackageName = BuildConfig.APPLICATION_ID,
                )
                server = Libbox.newCommandServer(NoOpCommandServerHandler, platformInterface)
                val overrideOptions = OverrideOptions().apply {
                    autoRedirect = false
                }
                // Start the box instance directly WITHOUT binding the command UNIX socket
                // so it never conflicts with an active VPN CommandServer.
                server.startOrReloadService(batchJson, overrideOptions)

                // Brief settle so loopback listeners are ready
                delay(120L)

                val effectiveUrl = testUrl.trim().ifBlank { DEFAULT_REAL_PING_URL }
                val effectiveTimeout = timeoutMs.coerceIn(2_000, 10_000)
                val semaphore = Semaphore(MAX_CONCURRENT_TESTS)

                val measured = coroutineScope {
                    validTargets.map { (profile, _) ->
                        val port = activePorts[profile.id]
                        async(Dispatchers.IO) {
                            semaphore.withPermit {
                                if (port == null) {
                                    PingResult(profile.id, -1L, false, "Proxy port unavailable")
                                } else {
                                    measureThroughLocalProxy(
                                        profile = profile,
                                        localPort = port,
                                        testUrl = effectiveUrl,
                                        timeoutMs = effectiveTimeout,
                                    )
                                }
                            }
                        }
                    }.awaitAll()
                }

                for (res in measured) {
                    resultsById[res.profileId] = res
                }
            } catch (t: Throwable) {
                VoidRayLogger.e(TAG, "Real-delay sing-box ping batch failed", t)
                for ((profile, _) in validTargets) {
                    resultsById.putIfAbsent(
                        profile.id,
                        PingResult(profile.id, -1L, false, t.message ?: "Ping error"),
                    )
                }
            } finally {
                runCatching { server?.closeService() }
                    .onFailure { VoidRayLogger.w(TAG, "closeService warning", it) }
                runCatching { server?.close() }
                    .onFailure { VoidRayLogger.w(TAG, "server.close warning", it) }
                runCatching { platformInterface?.shutdown() }
                    .onFailure { VoidRayLogger.w(TAG, "platformInterface.shutdown warning", it) }
            }

            profiles.map { p ->
                resultsById[p.id] ?: PingResult(p.id, -1L, false, "Unreachable")
            }
        }
    }

    /**
     * Measures accurate 1-RTT proxy delay (matching XTLS/libXray's `warm=true` & v2rayNG real-delay
     * semantics):
     * 1. Opens a tunnel through the local sing-box `mixed` inbound via HTTP `CONNECT` (+ TLS with SNI).
     * 2. Sends warmup `HEAD /generate_204` (`Connection: keep-alive`) to establish the proxy & TLS session
     *    and verify genuine end-to-end reachability (rejecting fake/blocked nodes).
     * 3. Sends a second `HEAD` over the exact same keep-alive socket and times ONLY that round-trip,
     *    eliminating 4-5x cold TCP/proxy/TLS handshake inflation.
     */
    private fun measureThroughLocalProxy(
        profile: ServerProfile,
        localPort: Int,
        testUrl: String,
        timeoutMs: Int,
    ): PingResult {
        var tunnelSocket: Socket? = null
        var activeSocket: Socket? = null
        return try {
            val uri = URI(testUrl)
            val isHttps = uri.scheme.equals("https", ignoreCase = true)
            val host = uri.host?.takeIf { it.isNotBlank() }
                ?: return PingResult(profile.id, -1L, false, "Invalid ping URL")
            val port = if (uri.port > 0) uri.port else if (isHttps) 443 else 80
            val path = buildString {
                append(uri.rawPath?.takeIf { it.isNotEmpty() } ?: "/")
                if (!uri.rawQuery.isNullOrEmpty()) {
                    append('?').append(uri.rawQuery)
                }
            }
            val hostHeader = if ((isHttps && port == 443) || (!isHttps && port == 80)) host else "$host:$port"

            val rawSocket = Socket().apply {
                tcpNoDelay = true
                soTimeout = timeoutMs
                connect(InetSocketAddress("127.0.0.1", localPort), timeoutMs)
            }
            tunnelSocket = rawSocket

            // Step 1: Establish proxy tunnel to target host:port via sing-box mixed HTTP CONNECT
            val connectReq = "CONNECT $host:$port HTTP/1.1\r\nHost: $host:$port\r\n\r\n"
            rawSocket.getOutputStream().write(connectReq.toByteArray(Charsets.US_ASCII))
            rawSocket.getOutputStream().flush()

            val rawIn = BufferedInputStream(rawSocket.getInputStream())
            val connectResp = readHttpResponseHeaders(rawIn)
            if (connectResp.statusCode !in 200..299) {
                return PingResult(profile.id, -1L, false, "Proxy CONNECT HTTP ${connectResp.statusCode}")
            }

            // Step 2: Upgrade tunnel to TLS with proper SNI for HTTPS endpoints
            val ioSocket: Socket = if (isHttps) {
                val ssl = (SSLSocketFactory.getDefault() as SSLSocketFactory)
                    .createSocket(rawSocket, host, port, true) as SSLSocket
                ssl.soTimeout = timeoutMs
                ssl.tcpNoDelay = true
                runCatching {
                    val params = ssl.sslParameters
                    params.serverNames = listOf(SNIHostName(host))
                    ssl.sslParameters = params
                }.onFailure { VoidRayLogger.w(TAG, "SNI setup warning for $host", it) }
                ssl.startHandshake()
                ssl
            } else {
                rawSocket
            }
            activeSocket = ioSocket

            val input = if (ioSocket === rawSocket) rawIn else BufferedInputStream(ioSocket.getInputStream())
            val output = ioSocket.getOutputStream()

            // Step 3: Warmup HEAD request over the tunnel (verifies real connectivity & warms TLS/proxy)
            val warmUpStartNanos = System.nanoTime()
            val warmUpReq = buildString {
                append("HEAD ").append(path).append(" HTTP/1.1\r\n")
                append("Host: ").append(hostHeader).append("\r\n")
                append("User-Agent: Mozilla/5.0\r\n")
                append("Connection: keep-alive\r\n\r\n")
            }
            output.write(warmUpReq.toByteArray(Charsets.US_ASCII))
            output.flush()

            val firstResp = readHttpResponseHeaders(input)
            val coldMs = ((System.nanoTime() - warmUpStartNanos) / 1_000_000L).coerceAtLeast(1L)
            if (firstResp.statusCode !in 200..399) {
                VoidRayLogger.w(TAG, "Real ping '${profile.name}': HTTP ${firstResp.statusCode}")
                return PingResult(profile.id, -1L, false, "HTTP ${firstResp.statusCode}")
            }

            // Step 4: Timed 2nd HEAD on the exact same keep-alive connection -> true 1-RTT delay
            val finalMs = if (!firstResp.connectionClose) {
                runCatching {
                    val probeStartNanos = System.nanoTime()
                    val probeReq = buildString {
                        append("HEAD ").append(path).append(" HTTP/1.1\r\n")
                        append("Host: ").append(hostHeader).append("\r\n")
                        append("User-Agent: Mozilla/5.0\r\n")
                        append("Connection: close\r\n\r\n")
                    }
                    output.write(probeReq.toByteArray(Charsets.US_ASCII))
                    output.flush()

                    val secondResp = readHttpResponseHeaders(input)
                    if (secondResp.statusCode in 200..399) {
                        ((System.nanoTime() - probeStartNanos) / 1_000_000L).coerceAtLeast(1L)
                    } else {
                        coldMs
                    }
                }.getOrDefault(coldMs)
            } else {
                coldMs
            }

            VoidRayLogger.i(TAG, "Real ping '${profile.name}': ${finalMs}ms (warm RTT, cold=${coldMs}ms, HTTP ${firstResp.statusCode})")
            PingResult(
                profileId = profile.id,
                latencyMs = finalMs,
                isReachable = true,
            )
        } catch (t: Throwable) {
            VoidRayLogger.w(TAG, "Real ping '${profile.name}' failed: ${t.javaClass.simpleName}: ${t.message}")
            PingResult(
                profileId = profile.id,
                latencyMs = -1L,
                isReachable = false,
                errorMessage = t.message ?: "Timeout",
            )
        } finally {
            runCatching { activeSocket?.close() }
                .onFailure { VoidRayLogger.w(TAG, "activeSocket close warning", it) }
            if (tunnelSocket !== activeSocket) {
                runCatching { tunnelSocket?.close() }
                    .onFailure { VoidRayLogger.w(TAG, "tunnelSocket close warning", it) }
            }
        }
    }

    private data class HttpHeaderResponse(
        val statusCode: Int,
        val connectionClose: Boolean,
    )

    private fun readHttpResponseHeaders(input: InputStream): HttpHeaderResponse {
        val statusLine = readAsciiLine(input)
            ?: throw IllegalStateException("Unexpected EOF reading HTTP status line")
        val parts = statusLine.split(' ')
        val statusCode = parts.getOrNull(1)?.toIntOrNull()
            ?: throw IllegalStateException("Malformed HTTP status line: $statusLine")

        var connectionClose = false
        while (true) {
            val line = readAsciiLine(input) ?: break
            if (line.isEmpty()) break
            if (line.startsWith("connection:", ignoreCase = true) &&
                line.contains("close", ignoreCase = true)
            ) {
                connectionClose = true
            }
        }
        return HttpHeaderResponse(statusCode = statusCode, connectionClose = connectionClose)
    }

    private fun readAsciiLine(input: InputStream): String? {
        val sb = StringBuilder(64)
        var prev = -1
        while (true) {
            val b = input.read()
            if (b == -1) {
                return if (sb.isEmpty()) null else sb.toString()
            }
            if (b == '\n'.code) {
                if (prev == '\r'.code && sb.isNotEmpty()) {
                    sb.setLength(sb.length - 1)
                }
                return sb.toString()
            }
            sb.append(b.toChar())
            prev = b
            if (sb.length > 8192) {
                throw IllegalStateException("HTTP header line exceeded limit")
            }
        }
    }

    private fun allocateFreeLoopbackPort(): Int? {
        return runCatching {
            ServerSocket(0).use { socket ->
                socket.reuseAddress = true
                socket.localPort
            }
        }.getOrNull()
    }

    private class HeadlessPingPlatformBridge(
        override val appContext: Context,
    ) : VpnPlatformBridge {
        override fun protectSocket(fd: Int): Boolean = true
        override fun openTun(config: TunConfiguration): Int {
            throw UnsupportedOperationException("TUN is not used for headless real-delay ping")
        }
        override fun closeTun() = Unit
        override fun updateUnderlyingNetworks(networks: Array<Network>?): Boolean = false
        override fun findConnectionOwnerUid(
            ipProtocol: Int,
            sourceAddress: String,
            sourcePort: Int,
            destinationAddress: String,
            destinationPort: Int,
        ): Int = -1
        override fun getPackagesForUid(uid: Int): Array<String>? = null
        override fun onEngineError(message: String) = Unit
        override fun onEngineStoppedUnexpectedly(reason: String?) = Unit
    }

    private object NoOpCommandServerHandler : CommandServerHandler {
        override fun serviceStop() = Unit
        override fun serviceReload() = Unit
        override fun getSystemProxyStatus(): SystemProxyStatus = SystemProxyStatus().apply {
            available = false
            enabled = false
        }
        override fun setSystemProxyEnabled(enabled: Boolean) = Unit
        override fun writeDebugMessage(message: String) {
            VoidRayLogger.w("SingBoxRealPingCore", message)
        }
        override fun connectSSHAgent(): Int = -1
        override fun triggerNativeCrash() = Unit
    }

    private companion object {
        const val TAG = "SingBoxRealPing"
        const val MAX_CONCURRENT_TESTS = 3
        const val DEFAULT_REAL_PING_URL = "https://www.gstatic.com/generate_204"
    }
}
