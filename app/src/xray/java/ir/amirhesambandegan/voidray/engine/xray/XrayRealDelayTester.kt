package ir.amirhesambandegan.voidray.engine.xray

import ir.amirhesambandegan.voidray.core.common.AppResult
import ir.amirhesambandegan.voidray.core.util.VoidRayLogger
import ir.amirhesambandegan.voidray.data.mapper.UniversalConfigBuilder
import ir.amirhesambandegan.voidray.domain.model.AppSettings
import ir.amirhesambandegan.voidray.domain.model.PingResult
import ir.amirhesambandegan.voidray.domain.model.ServerProfile
import ir.amirhesambandegan.voidray.engine.api.RealDelayTester
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/**
 * Measures true end-to-end proxy latency via `libXray`'s native `pingBatch` method.
 */
class XrayRealDelayTester(
    private val configBuilder: UniversalConfigBuilder,
    private val bridge: XrayBridge,
) : RealDelayTester {

    private val pingMutex = Mutex()

    override suspend fun measureRealDelay(
        profile: ServerProfile,
        settings: AppSettings,
        testUrl: String,
        timeoutMs: Int,
    ): PingResult {
        return measureAllRealDelays(listOf(profile), settings, testUrl, timeoutMs)
            .firstOrNull()
            ?: PingResult(profile.id, -1L, false, "Ping failed")
    }

    override suspend fun measureAllRealDelays(
        profiles: List<ServerProfile>,
        settings: AppSettings,
        testUrl: String,
        timeoutMs: Int,
    ): List<PingResult> = pingMutex.withLock {
        if (profiles.isEmpty()) return@withLock emptyList()

        withContext(Dispatchers.IO) {
            val resultsById = LinkedHashMap<String, PingResult>()
            val validEntries = mutableListOf<Pair<ServerProfile, XrayPingBatchItem>>()

            for (profile in profiles) {
                val jsonResult = configBuilder.buildXrayPingJson(profile, settings)
                val xrayJson = jsonResult.getOrNull()
                if (xrayJson == null) {
                    resultsById[profile.id] = PingResult(
                        profileId = profile.id,
                        latencyMs = -1L,
                        isReachable = false,
                        errorMessage = jsonResult.errorOrNull()?.message ?: "Unsupported in Xray",
                    )
                    continue
                }
                validEntries.add(profile to XrayPingBatchItem(xrayJson = xrayJson, outboundTag = "proxy"))
            }

            if (validEntries.isEmpty()) {
                return@withContext profiles.map { p ->
                    resultsById[p.id] ?: PingResult(p.id, -1L, false, "Unsupported")
                }
            }

            val timeoutSec = ((timeoutMs + 999) / 1000).coerceIn(3, 15)
            val effectiveUrl = testUrl.trim().ifBlank { DEFAULT_PING_URL }

            // libXray.pingBatch enforces a strict maximum of 5 configs per invocation.
            // warm = true runs 2 consecutive HEAD requests over the same keep-alive tunnel and
            // reports the 2nd request's RTT, eliminating cold TCP/proxy/TLS handshake inflation.
            for (batch in validEntries.chunked(MAX_BATCH_SIZE)) {
                val fallbackForCold = mutableListOf<Pair<ServerProfile, XrayPingBatchItem>>()
                when (
                    val batchRes = bridge.pingBatch(
                        items = batch.map { it.second },
                        url = effectiveUrl,
                        timeoutSeconds = timeoutSec,
                        warm = true,
                    )
                ) {
                    is AppResult.Success -> {
                        val items = batchRes.value
                        batch.forEachIndexed { idx, entry ->
                            val (profile, _) = entry
                            val item = items.getOrNull(idx)
                            if (item != null && item.success && item.delayMs > 0L) {
                                VoidRayLogger.i(TAG, "Real ping '${profile.name}': ${item.delayMs}ms (warm)")
                                resultsById[profile.id] = PingResult(
                                    profileId = profile.id,
                                    latencyMs = item.delayMs,
                                    isReachable = true,
                                )
                            } else {
                                val err = item?.error ?: "Timeout"
                                if (err.contains("keep-alive", ignoreCase = true) ||
                                    err.contains("reused", ignoreCase = true)
                                ) {
                                    fallbackForCold.add(entry)
                                } else {
                                    VoidRayLogger.w(TAG, "Real ping '${profile.name}' failed: $err")
                                    resultsById[profile.id] = PingResult(
                                        profileId = profile.id,
                                        latencyMs = -1L,
                                        isReachable = false,
                                        errorMessage = err,
                                    )
                                }
                            }
                        }
                    }

                    is AppResult.Failure -> {
                        VoidRayLogger.e(TAG, "libXray.pingBatch failed: ${batchRes.error.message}")
                        for ((profile, _) in batch) {
                            resultsById[profile.id] = PingResult(
                                profileId = profile.id,
                                latencyMs = -1L,
                                isReachable = false,
                                errorMessage = batchRes.error.message,
                            )
                        }
                    }
                }

                // If a custom ping URL did not support keep-alive, fall back to a cold probe.
                if (fallbackForCold.isNotEmpty()) {
                    when (
                        val coldRes = bridge.pingBatch(
                            items = fallbackForCold.map { it.second },
                            url = effectiveUrl,
                            timeoutSeconds = timeoutSec,
                            warm = false,
                        )
                    ) {
                        is AppResult.Success -> {
                            fallbackForCold.forEachIndexed { idx, (profile, _) ->
                                val item = coldRes.value.getOrNull(idx)
                                if (item != null && item.success && item.delayMs > 0L) {
                                    VoidRayLogger.i(TAG, "Real ping '${profile.name}': ${item.delayMs}ms (cold fallback)")
                                    resultsById[profile.id] = PingResult(profile.id, item.delayMs, true)
                                } else {
                                    val err = item?.error ?: "Timeout"
                                    resultsById[profile.id] = PingResult(profile.id, -1L, false, err)
                                }
                            }
                        }

                        is AppResult.Failure -> {
                            for ((profile, _) in fallbackForCold) {
                                resultsById[profile.id] = PingResult(profile.id, -1L, false, coldRes.error.message)
                            }
                        }
                    }
                }
            }

            profiles.map { p ->
                resultsById[p.id] ?: PingResult(p.id, -1L, false, "Timeout")
            }
        }
    }

    private companion object {
        const val TAG = "XrayRealPing"
        const val MAX_BATCH_SIZE = 5
        const val DEFAULT_PING_URL = "https://www.gstatic.com/generate_204"
    }
}
