package ir.amirhesambandegan.voidray.engine.api

import android.content.Context
import ir.amirhesambandegan.voidray.core.common.AppResult
import ir.amirhesambandegan.voidray.domain.model.AppSettings
import ir.amirhesambandegan.voidray.domain.model.VpnEngineType
import ir.amirhesambandegan.voidray.domain.model.VpnStatistics
import kotlinx.coroutines.flow.StateFlow

/**
 * Shared contract implemented by both sing-box (libbox) and Xray-core (libXray) adapters.
 */
interface VpnEngine {
    val engineType: VpnEngineType
    val state: StateFlow<EngineState>
    val statistics: StateFlow<VpnStatistics>

    suspend fun initialize(context: Context)

    suspend fun validateConfig(rawConfig: String, settings: AppSettings): AppResult<Unit>

    suspend fun start(
        config: EngineConfig,
        platform: VpnPlatformBridge,
    ): AppResult<Unit>

    suspend fun stop()

    suspend fun reload(
        config: EngineConfig,
        platform: VpnPlatformBridge,
    ): AppResult<Unit>

    suspend fun onNetworkChanged()

    fun isRunning(): Boolean

    fun getStatistics(): VpnStatistics

    fun getVersion(): String

    suspend fun release()
}
