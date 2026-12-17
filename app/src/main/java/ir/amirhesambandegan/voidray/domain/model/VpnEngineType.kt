package ir.amirhesambandegan.voidray.domain.model

enum class VpnEngineType(val configKey: String) {
    SING_BOX("singbox"),
    XRAY("xray");

    companion object {
        fun fromConfigKey(value: String?): VpnEngineType {
            return when (value?.trim()?.lowercase()) {
                "xray", "xray-core" -> XRAY
                else -> SING_BOX
            }
        }
    }
}
