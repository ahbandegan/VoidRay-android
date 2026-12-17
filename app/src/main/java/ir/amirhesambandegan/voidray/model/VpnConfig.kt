
package ir.amirhesambandegan.voidray.model

data class VpnConfig(
    val id: String,
    val name: String,
    val serverAddress: String,
    val serverPort: Int,
    val engineType: VpnEngineType,
    val rawConfig: String
)
