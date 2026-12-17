package ir.amirhesambandegan.voidray.domain.model

/**
 * Single source of truth for the live VPN connection lifecycle state.
 */
sealed interface VpnConnectionState {

    data object Disconnected : VpnConnectionState

    data object Preparing : VpnConnectionState

    data class Connecting(
        val serverId: String,
        val serverName: String,
    ) : VpnConnectionState

    data class Connected(
        val serverId: String,
        val serverName: String,
        val engineType: VpnEngineType,
        val connectedSinceMs: Long,
    ) : VpnConnectionState

    data class Reconnecting(
        val serverId: String,
        val serverName: String,
        val reason: String,
    ) : VpnConnectionState

    data class Disconnecting(
        val serverName: String? = null,
    ) : VpnConnectionState

    data class Error(
        val message: String,
        val errorCode: String? = null,
    ) : VpnConnectionState

    val isActive: Boolean
        get() = this is Connecting || this is Connected || this is Reconnecting
}
