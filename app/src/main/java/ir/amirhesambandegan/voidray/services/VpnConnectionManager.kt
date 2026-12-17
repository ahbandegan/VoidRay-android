package ir.amirhesambandegan.voidray.services

import ir.amirhesambandegan.voidray.core.common.AppResult
import ir.amirhesambandegan.voidray.domain.model.VpnConnectionState
import ir.amirhesambandegan.voidray.domain.model.VpnStatistics
import ir.amirhesambandegan.voidray.domain.repository.VpnRepository
import kotlinx.coroutines.flow.StateFlow

/**
 * Convenience coordinator for UI/ViewModels to observe live VPN state/stats and trigger actions.
 */
class VpnConnectionManager(
    private val vpnRepository: VpnRepository,
    private val permissionManager: VpnPermissionManager,
) {
    val state: StateFlow<VpnConnectionState> = vpnRepository.connectionState
    val statistics: StateFlow<VpnStatistics> = vpnRepository.statistics

    fun prepareVpnIntent() = permissionManager.prepareVpnIntent()

    fun hasVpnPermission(): Boolean = permissionManager.hasVpnPermission()

    suspend fun connect(profileId: String? = null): AppResult<Unit> = vpnRepository.connect(profileId)

    suspend fun disconnect(): AppResult<Unit> = vpnRepository.disconnect()

    suspend fun reconnect(): AppResult<Unit> = vpnRepository.reconnect()
}
