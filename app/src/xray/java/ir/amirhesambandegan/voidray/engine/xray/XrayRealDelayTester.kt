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
            for (batch in validEntries.chunked(MAX_BATCH_SIZE)) {
                when (
                    val batchRes = bridge.pingBatch(
                        items = batch.map { it.second },
                        url = effectiveUrl,
                        timeoutSeconds = timeoutSec,
                        warm = false,
                    )
                ) {
                    is AppResult.Success -> {
                        val items = batchRes.value
                        batch.forEachIndexed { idx, (profile, _) ->
                            val item = items.getOrNull(idx)
                            if (item != null && item.success && item.delayMs > 0L) {
                                VoidRayLogger.i(TAG, "Real ping '${profile.name}': ${item.delayMs}ms")
                                resultsById[profile.id] = PingResult(
                                    profileId = profile.id,
                                    latencyMs = item.delayMs,
                                    isReachable = true,
                                )
                            } else {
                                val err = item?.error ?: "Timeout"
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
