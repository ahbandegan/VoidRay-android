package ir.amirhesambandegan.voidray.domain.usecase

import ir.amirhesambandegan.voidray.core.common.AppResult
import ir.amirhesambandegan.voidray.domain.repository.VpnRepository

class ConnectVpnUseCase(
    private val vpnRepository: VpnRepository,
) {
    suspend operator fun invoke(profileId: String? = null): AppResult<Unit> =
        vpnRepository.connect(profileId)
}

class DisconnectVpnUseCase(
    private val vpnRepository: VpnRepository,
) {
    suspend operator fun invoke(): AppResult<Unit> =
        vpnRepository.disconnect()
}

class ToggleVpnUseCase(
    private val vpnRepository: VpnRepository,
) {
    suspend operator fun invoke(profileId: String? = null): AppResult<Unit> {
        return if (vpnRepository.connectionState.value.isActive) {
            vpnRepository.disconnect()
        } else {
            vpnRepository.connect(profileId)
        }
    }
}

class ReconnectVpnUseCase(
    private val vpnRepository: VpnRepository,
) {
    suspend operator fun invoke(): AppResult<Unit> =
        vpnRepository.reconnect()
}
