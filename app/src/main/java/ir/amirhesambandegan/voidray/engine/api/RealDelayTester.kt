package ir.amirhesambandegan.voidray.engine.api

import ir.amirhesambandegan.voidray.domain.model.AppSettings
import ir.amirhesambandegan.voidray.domain.model.PingResult
import ir.amirhesambandegan.voidray.domain.model.ServerProfile

/**
 * Measures true end-to-end proxy latency (HTTP 204 round-trip through the actual proxy protocol)
 * using the active flavor's native core (`libbox` or `libXray`).
 */
interface RealDelayTester {
    suspend fun measureRealDelay(
        profile: ServerProfile,
        settings: AppSettings,
        testUrl: String,
        timeoutMs: Int,
    ): PingResult

    suspend fun measureAllRealDelays(
        profiles: List<ServerProfile>,
        settings: AppSettings,
        testUrl: String,
        timeoutMs: Int,
    ): List<PingResult>
}
