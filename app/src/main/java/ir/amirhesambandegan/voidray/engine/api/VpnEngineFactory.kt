package ir.amirhesambandegan.voidray.engine.api

import android.content.Context
import ir.amirhesambandegan.voidray.core.common.AppError
import ir.amirhesambandegan.voidray.core.common.AppResult
import ir.amirhesambandegan.voidray.domain.model.VpnEngineType

/**
 * Flavor-specific provider implemented separately in `src/singbox` and `src/xray`.
 * Keeps native SDK imports completely isolated per product flavor.
 */
interface EngineProvider {
    val supportedEngineType: VpnEngineType
    fun createEngine(): VpnEngine
    fun getNativeVersion(): String
    fun createRealDelayTester(context: Context): RealDelayTester? = null
}

class VpnEngineFactory(
    private val flavorProvider: EngineProvider,
) {
    val activeFlavorEngine: VpnEngineType
        get() = flavorProvider.supportedEngineType

    fun createForActiveFlavor(): VpnEngine = flavorProvider.createEngine()

    fun createRealDelayTester(context: Context): RealDelayTester? =
        flavorProvider.createRealDelayTester(context)

    fun create(requestedType: VpnEngineType): AppResult<VpnEngine> {
        if (requestedType != flavorProvider.supportedEngineType) {
            return AppResult.Failure(
                AppError.UnsupportedEngine(
                    message = "This VoidRay build only includes ${flavorProvider.supportedEngineType.configKey}; requested ${requestedType.configKey}.",
                    requestedEngine = requestedType.configKey,
                    activeFlavorEngine = flavorProvider.supportedEngineType.configKey,
                ),
            )
        }
        return AppResult.Success(flavorProvider.createEngine())
    }

    fun getActiveEngineVersion(): String = flavorProvider.getNativeVersion()
}
