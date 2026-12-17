package ir.amirhesambandegan.voidray.engine

import ir.amirhesambandegan.voidray.engine.singbox.SingBoxEngine
import ir.amirhesambandegan.voidray.engine.xray.XrayEngine
import ir.amirhesambandegan.voidray.model.VpnEngineType

object VpnEngineFactory {

    fun create(type: VpnEngineType): VpnEngine {
        return when (type) {
            VpnEngineType.SING_BOX -> SingBoxEngine()
            VpnEngineType.XRAY -> XrayEngine()
        }
    }
}
