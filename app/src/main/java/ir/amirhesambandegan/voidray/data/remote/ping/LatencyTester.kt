package ir.amirhesambandegan.voidray.data.remote.ping

import ir.amirhesambandegan.voidray.core.common.Constants
import ir.amirhesambandegan.voidray.domain.model.PingResult
import ir.amirhesambandegan.voidray.domain.model.ServerProfile
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import java.net.InetSocketAddress
import java.net.Socket

/**
 * Measures TCP handshake RTT to proxy servers with bounded concurrency.
 */
class LatencyTester(
    private val timeoutMs: Int = Constants.DEFAULT_PING_TIMEOUT_MS,
    private val maxConcurrency: Int = 6,
) {

    suspend fun measureTcpLatency(profile: ServerProfile): PingResult = withContext(Dispatchers.IO) {
        if (profile.serverAddress.isBlank() || profile.serverPort !in 1..65535) {
            return@withContext PingResult(
                profileId = profile.id,
                latencyMs = -1L,
                isReachable = false,
                errorMessage = "Missing server host or port",
            )
        }

        val startNanos = System.nanoTime()
        return@withContext try {
            Socket().use { socket ->
                socket.connect(InetSocketAddress(profile.serverAddress, profile.serverPort), timeoutMs)
            }
            val elapsedMs = ((System.nanoTime() - startNanos) / 1_000_000L).coerceAtLeast(1L)
            PingResult(
                profileId = profile.id,
                latencyMs = elapsedMs,
                isReachable = true,
            )
        } catch (t: Throwable) {
            PingResult(
                profileId = profile.id,
                latencyMs = -1L,
                isReachable = false,
                errorMessage = t.message ?: "Unreachable",
            )
        }
    }

    suspend fun measureAll(profiles: List<ServerProfile>): List<PingResult> = coroutineScope {
        val semaphore = Semaphore(maxConcurrency)
        profiles.map { profile ->
            async {
                semaphore.withPermit {
                    measureTcpLatency(profile)
                }
            }
        }.awaitAll()
    }
}
