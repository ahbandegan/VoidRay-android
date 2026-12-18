package ir.amirhesambandegan.voidray.engine

import android.content.Context
import ir.amirhesambandegan.voidray.data.mapper.UniversalConfigBuilder
import ir.amirhesambandegan.voidray.domain.model.VpnEngineType
import ir.amirhesambandegan.voidray.engine.api.EngineProvider
import ir.amirhesambandegan.voidray.engine.api.RealDelayTester
import ir.amirhesambandegan.voidray.engine.api.VpnEngine
import ir.amirhesambandegan.voidray.engine.xray.XrayBridge
import ir.amirhesambandegan.voidray.engine.xray.XrayConfigMapper
import ir.amirhesambandegan.voidray.engine.xray.XrayEngine
import ir.amirhesambandegan.voidray.engine.xray.XrayRealDelayTester

/**
 * Xray product flavor binding for [EngineProvider].
 * Compiled ONLY into the `xray` flavor so `singbox` builds never touch `libXray.aar`.
 */
class FlavorEngineProvider(
    private val configBuilder: UniversalConfigBuilder,
) : EngineProvider {

    private val bridge = XrayBridge()

    override val supportedEngineType: VpnEngineType = VpnEngineType.XRAY

    override fun createEngine(): VpnEngine {
        return XrayEngine(
            configMapper = XrayConfigMapper(configBuilder),
            bridge = bridge,
        )
    }

    override fun getNativeVersion(): String {
        return bridge.xrayVersion().getOrNull()?.takeIf { it.isNotBlank() } ?: "libXray-v3"
    }

    override fun createRealDelayTester(context: Context): RealDelayTester {
        return XrayRealDelayTester(configBuilder, bridge)
    }
}
