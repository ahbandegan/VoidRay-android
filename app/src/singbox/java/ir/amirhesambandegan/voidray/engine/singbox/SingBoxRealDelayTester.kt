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
import java.io.File
import java.net.HttpURLConnection
import java.net.InetSocketAddress
import java.net.Proxy
import java.net.ServerSocket
import java.net.URL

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

    private fun measureThroughLocalProxy(
        profile: ServerProfile,
        localPort: Int,
        testUrl: String,
        timeoutMs: Int,
    ): PingResult {
        var connection: HttpURLConnection? = null
        val startNanos = System.nanoTime()
        return try {
            val proxy = Proxy(Proxy.Type.HTTP, InetSocketAddress("127.0.0.1", localPort))
            connection = (URL(testUrl).openConnection(proxy) as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = timeoutMs
                readTimeout = timeoutMs
                instanceFollowRedirects = false
                useCaches = false
                setRequestProperty("Connection", "close")
                setRequestProperty("User-Agent", "Mozilla/5.0")
            }
            val statusCode = connection.responseCode
            val elapsedMs = ((System.nanoTime() - startNanos) / 1_000_000L).coerceAtLeast(1L)
            if (statusCode in 200..399) {
                VoidRayLogger.i(TAG, "Real ping '${profile.name}': ${elapsedMs}ms (HTTP $statusCode)")
                PingResult(
                    profileId = profile.id,
                    latencyMs = elapsedMs,
                    isReachable = true,
                )
            } else {
                VoidRayLogger.w(TAG, "Real ping '${profile.name}': HTTP $statusCode")
                PingResult(
                    profileId = profile.id,
                    latencyMs = -1L,
                    isReachable = false,
                    errorMessage = "HTTP $statusCode",
                )
            }
        } catch (t: Throwable) {
            VoidRayLogger.w(TAG, "Real ping '${profile.name}' failed: ${t.javaClass.simpleName}: ${t.message}")
            PingResult(
                profileId = profile.id,
                latencyMs = -1L,
                isReachable = false,
                errorMessage = t.message ?: "Timeout",
            )
        } finally {
            runCatching { connection?.disconnect() }
                .onFailure { VoidRayLogger.w(TAG, "disconnect warning", it) }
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
        const val MAX_CONCURRENT_TESTS = 6
        const val DEFAULT_REAL_PING_URL = "https://www.gstatic.com/generate_204"
    }
}
