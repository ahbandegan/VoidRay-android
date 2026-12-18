package ir.amirhesambandegan.voidray.domain.usecase

import ir.amirhesambandegan.voidray.core.common.AppResult
import ir.amirhesambandegan.voidray.domain.model.ImportResult
import ir.amirhesambandegan.voidray.domain.model.PingResult
import ir.amirhesambandegan.voidray.domain.model.ServerProfile
import ir.amirhesambandegan.voidray.domain.model.VpnConnectionState
import ir.amirhesambandegan.voidray.domain.repository.ProfileRepository
import ir.amirhesambandegan.voidray.domain.repository.VpnRepository
import kotlinx.coroutines.flow.Flow

class GetProfilesUseCase(
    private val profileRepository: ProfileRepository,
) {
    fun observeAll(): Flow<List<ServerProfile>> = profileRepository.observeProfiles()
    fun observeSelected(): Flow<ServerProfile?> = profileRepository.observeSelectedProfile()
    suspend fun getById(profileId: String): ServerProfile? = profileRepository.getProfileById(profileId)
}

class SelectProfileUseCase(
    private val profileRepository: ProfileRepository,
    private val vpnRepository: VpnRepository,
) {
    suspend operator fun invoke(
        profileId: String,
        reconnectIfConnected: Boolean = true,
    ): AppResult<Unit> {
        val result = profileRepository.selectProfile(profileId)
        if (result.isFailure) return result

        if (reconnectIfConnected && vpnRepository.connectionState.value is VpnConnectionState.Connected) {
            return vpnRepository.connect(profileId)
        }
        return AppResult.Success(Unit)
    }
}

class ImportProfileUseCase(
    private val profileRepository: ProfileRepository,
) {
    suspend operator fun invoke(
        rawText: String,
        fallbackName: String? = null,
    ): AppResult<ImportResult> {
        return profileRepository.importFromText(
            rawText = rawText,
            subscriptionId = null,
            fallbackName = fallbackName,
        )
    }
}

class DeleteProfileUseCase(
    private val profileRepository: ProfileRepository,
    private val vpnRepository: VpnRepository,
) {
    suspend operator fun invoke(profileId: String): AppResult<Unit> {
        val currentState = vpnRepository.connectionState.value
        val isActiveProfile = when (currentState) {
            is VpnConnectionState.Connected -> currentState.serverId == profileId
            is VpnConnectionState.Connecting -> currentState.serverId == profileId
            is VpnConnectionState.Reconnecting -> currentState.serverId == profileId
            else -> false
        }
        if (isActiveProfile) {
            vpnRepository.disconnect()
        }
        return profileRepository.deleteProfile(profileId)
    }
}

class ExportProfileUseCase(
    private val profileRepository: ProfileRepository,
) {
    suspend operator fun invoke(profileId: String): AppResult<String> =
        profileRepository.exportProfile(profileId)
}

class UpdateProfileUseCase(
    private val profileRepository: ProfileRepository,
) {
    suspend operator fun invoke(profile: ServerProfile): AppResult<ServerProfile> =
        profileRepository.updateProfile(profile)
}

class TestProfileLatencyUseCase(
    private val vpnRepository: VpnRepository,
) {
    suspend fun testSingle(profileId: String): AppResult<PingResult> =
        vpnRepository.pingProfile(profileId)

    suspend fun testAll(): AppResult<List<PingResult>> =
        vpnRepository.pingAllProfiles()
}
