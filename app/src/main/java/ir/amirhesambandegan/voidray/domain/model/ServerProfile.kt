package ir.amirhesambandegan.voidray.domain.model

import java.util.UUID

/**
 * Engine-independent representation of a saved VPN server profile.
 */
data class ServerProfile(
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    val protocol: ProxyProtocol,
    val serverAddress: String,
    val serverPort: Int,
    val engineType: VpnEngineType,
    val rawUri: String? = null,
    val rawConfig: String,
    val subscriptionId: String? = null,
    val latencyMs: Long? = null,
    val isSelected: Boolean = false,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = createdAt,
) {
    val isReachable: Boolean
        get() = latencyMs != null && latencyMs >= 0L
}
