
package ir.amirhesambandegan.voidray.state

sealed interface VpnConnectionState {

    data object Disconnected : VpnConnectionState

    data object Connecting : VpnConnectionState

    data class Connected(
        val serverName: String
    ) : VpnConnectionState

    data class Disconnecting(
        val serverName: String? = null
    ) : VpnConnectionState

    data class Error(
        val message: String
    ) : VpnConnectionState
}
