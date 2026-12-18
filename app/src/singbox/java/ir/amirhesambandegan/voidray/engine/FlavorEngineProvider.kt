package ir.amirhesambandegan.voidray.engine

import android.content.Context
import io.nekohasekai.libbox.Libbox
import ir.amirhesambandegan.voidray.data.mapper.UniversalConfigBuilder
import ir.amirhesambandegan.voidray.domain.model.VpnEngineType
import ir.amirhesambandegan.voidray.engine.api.EngineProvider
import ir.amirhesambandegan.voidray.engine.api.RealDelayTester
import ir.amirhesambandegan.voidray.engine.api.VpnEngine
import ir.amirhesambandegan.voidray.engine.singbox.SingBoxConfigMapper
import ir.amirhesambandegan.voidray.engine.singbox.SingBoxEngine
import ir.amirhesambandegan.voidray.engine.singbox.SingBoxRealDelayTester

/**
 * Sing-box product flavor binding for [EngineProvider].
 * Compiled ONLY into the `singbox` flavor so `xray` builds never touch `libbox`.
 */
class FlavorEngineProvider(
    private val configBuilder: UniversalConfigBuilder,
) : EngineProvider {

    override val supportedEngineType: VpnEngineType = VpnEngineType.SING_BOX

    override fun createEngine(): VpnEngine {
        return SingBoxEngine(SingBoxConfigMapper(configBuilder))
    }

    override fun getNativeVersion(): String {
        return runCatching { Libbox.version() }.getOrDefault("1.14.0")
    }

    override fun createRealDelayTester(context: Context): RealDelayTester {
        return SingBoxRealDelayTester(context.applicationContext, configBuilder)
    }
}
