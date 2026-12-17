package ir.amirhesambandegan.voidray.services

import ir.amirhesambandegan.voidray.domain.model.VpnConnectionState
import ir.amirhesambandegan.voidray.domain.model.VpnStatistics
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Single source of truth for live VPN state and traffic statistics, shared between
 * [VoidRayVpnService] and the rest of the app via Koin singleton injection.
 */
class VpnStateHolder {

    private val _connectionState = MutableStateFlow<VpnConnectionState>(VpnConnectionState.Disconnected)
    val connectionState: StateFlow<VpnConnectionState> = _connectionState.asStateFlow()

    private val _statistics = MutableStateFlow(VpnStatistics())
    val statistics: StateFlow<VpnStatistics> = _statistics.asStateFlow()

    private val _activeProfileId = MutableStateFlow<String?>(null)
    val activeProfileId: StateFlow<String?> = _activeProfileId.asStateFlow()

    fun updateConnectionState(state: VpnConnectionState) {
        _connectionState.value = state
        when (state) {
            is VpnConnectionState.Connecting -> _activeProfileId.value = state.serverId
            is VpnConnectionState.Connected -> _activeProfileId.value = state.serverId
            is VpnConnectionState.Reconnecting -> _activeProfileId.value = state.serverId
            is VpnConnectionState.Disconnected,
            is VpnConnectionState.Error,
            -> {
                _activeProfileId.value = null
                _statistics.value = VpnStatistics()
            }

            is VpnConnectionState.Preparing,
            is VpnConnectionState.Disconnecting,
            -> Unit
        }
    }

    fun updateStatistics(stats: VpnStatistics) {
        _statistics.value = stats
    }

    fun resetStatistics() {
        _statistics.value = VpnStatistics()
    }
}
