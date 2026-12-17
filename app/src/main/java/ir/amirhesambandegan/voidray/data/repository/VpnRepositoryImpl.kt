package ir.amirhesambandegan.voidray.data.repository

import ir.amirhesambandegan.voidray.core.common.AppError
import ir.amirhesambandegan.voidray.core.common.AppResult
import ir.amirhesambandegan.voidray.core.util.VoidRayLogEntry
import ir.amirhesambandegan.voidray.core.util.VoidRayLogger
import ir.amirhesambandegan.voidray.data.remote.ping.LatencyTester
import ir.amirhesambandegan.voidray.domain.model.PingResult
import ir.amirhesambandegan.voidray.domain.model.VpnConnectionState
import ir.amirhesambandegan.voidray.domain.model.VpnEngineType
import ir.amirhesambandegan.voidray.domain.model.VpnStatistics
import ir.amirhesambandegan.voidray.domain.repository.ProfileRepository
import ir.amirhesambandegan.voidray.domain.repository.VpnRepository
import ir.amirhesambandegan.voidray.engine.api.VpnEngineFactory
import ir.amirhesambandegan.voidray.services.VpnServiceController
import ir.amirhesambandegan.voidray.services.VpnStateHolder
import kotlinx.coroutines.flow.StateFlow

class VpnRepositoryImpl(
    private val stateHolder: VpnStateHolder,
    private val serviceController: VpnServiceController,
    private val profileRepository: ProfileRepository,
    private val engineFactory: VpnEngineFactory,
    private val latencyTester: LatencyTester,
) : VpnRepository {

    override val connectionState: StateFlow<VpnConnectionState> = stateHolder.connectionState
    override val statistics: StateFlow<VpnStatistics> = stateHolder.statistics
    override val logs: StateFlow<List<VoidRayLogEntry>> = VoidRayLogger.logs
    override val activeFlavorEngine: VpnEngineType = engineFactory.activeFlavorEngine

    override suspend fun connect(profileId: String?): AppResult<Unit> {
        val targetProfile = if (!profileId.isNullOrBlank()) {
            profileRepository.getProfileById(profileId)
        } else {
            profileRepository.getSelectedProfile()
        } ?: return AppResult.Failure(AppError.Validation("No VPN profile selected"))

        if (!serviceController.hasPermission()) {
            stateHolder.updateConnectionState(VpnConnectionState.Preparing)
            return AppResult.Failure(
                AppError.Permission("VPN permission is required before connecting"),
            )
        }

        // Persist selection if connecting to a specific profile
        if (!targetProfile.isSelected) {
            profileRepository.selectProfile(targetProfile.id)
        }

        stateHolder.updateConnectionState(
            VpnConnectionState.Connecting(
                serverId = targetProfile.id,
                serverName = targetProfile.name,
            ),
        )
        val dispatchResult = serviceController.connect(targetProfile.id)
        if (dispatchResult is AppResult.Failure) {
            stateHolder.updateConnectionState(VpnConnectionState.Error(dispatchResult.error.message))
        }
        return dispatchResult
    }

    override suspend fun disconnect(): AppResult<Unit> {
        val currentName = when (val s = stateHolder.connectionState.value) {
            is VpnConnectionState.Connected -> s.serverName
            is VpnConnectionState.Connecting -> s.serverName
            is VpnConnectionState.Reconnecting -> s.serverName
            else -> null
        }
        if (stateHolder.connectionState.value.isActive) {
            stateHolder.updateConnectionState(VpnConnectionState.Disconnecting(currentName))
        }
        return serviceController.disconnect()
    }

    override suspend fun reconnect(): AppResult<Unit> {
        val targetId = stateHolder.activeProfileId.value
            ?: profileRepository.getSelectedProfile()?.id
            ?: return AppResult.Failure(AppError.Validation("No VPN profile available to reconnect"))
        return serviceController.reconnect(targetId)
    }

    override suspend fun pingProfile(profileId: String): AppResult<PingResult> {
        val profile = profileRepository.getProfileById(profileId)
            ?: return AppResult.Failure(AppError.Validation("Profile not found"))
        val result = latencyTester.measureTcpLatency(profile)
        profileRepository.updateLatency(profile.id, result.latencyMs)
        return AppResult.Success(result)
    }

    override suspend fun pingAllProfiles(): AppResult<List<PingResult>> {
        val profiles = profileRepository.getAllProfiles()
        if (profiles.isEmpty()) {
            return AppResult.Success(emptyList())
        }
        val results = latencyTester.measureAll(profiles)
        for (result in results) {
            profileRepository.updateLatency(result.profileId, result.latencyMs)
        }
        return AppResult.Success(results)
    }

    override fun getEngineVersion(): String = engineFactory.getActiveEngineVersion()

    override fun clearLogs() {
        VoidRayLogger.clear()
    }
}
