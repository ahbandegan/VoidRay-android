package ir.amirhesambandegan.voidray.domain.repository

import ir.amirhesambandegan.voidray.core.common.AppResult
import ir.amirhesambandegan.voidray.core.util.VoidRayLogEntry
import ir.amirhesambandegan.voidray.domain.model.PingResult
import ir.amirhesambandegan.voidray.domain.model.VpnConnectionState
import ir.amirhesambandegan.voidray.domain.model.VpnEngineType
import ir.amirhesambandegan.voidray.domain.model.VpnStatistics
import kotlinx.coroutines.flow.StateFlow

interface VpnRepository {
    val connectionState: StateFlow<VpnConnectionState>
    val statistics: StateFlow<VpnStatistics>
    val logs: StateFlow<List<VoidRayLogEntry>>
    val activeFlavorEngine: VpnEngineType

    suspend fun connect(profileId: String? = null): AppResult<Unit>
    suspend fun disconnect(): AppResult<Unit>
    suspend fun reconnect(): AppResult<Unit>
    suspend fun pingProfile(profileId: String): AppResult<PingResult>
    suspend fun pingAllProfiles(): AppResult<List<PingResult>>
    fun getEngineVersion(): String
    fun clearLogs()
}
