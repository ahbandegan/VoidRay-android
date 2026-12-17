package ir.amirhesambandegan.voidray.domain.usecase

import ir.amirhesambandegan.voidray.core.util.VoidRayLogEntry
import ir.amirhesambandegan.voidray.domain.model.TrafficRecord
import ir.amirhesambandegan.voidray.domain.model.TrafficSummary
import ir.amirhesambandegan.voidray.domain.model.VpnConnectionState
import ir.amirhesambandegan.voidray.domain.model.VpnStatistics
import ir.amirhesambandegan.voidray.domain.repository.TrafficHistoryRepository
import ir.amirhesambandegan.voidray.domain.repository.VpnRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow

class ObserveVpnStateUseCase(
    private val vpnRepository: VpnRepository,
) {
    operator fun invoke(): StateFlow<VpnConnectionState> = vpnRepository.connectionState
}

class ObserveVpnStatisticsUseCase(
    private val vpnRepository: VpnRepository,
) {
    operator fun invoke(): StateFlow<VpnStatistics> = vpnRepository.statistics
}

class ObserveVpnLogsUseCase(
    private val vpnRepository: VpnRepository,
) {
    operator fun invoke(): StateFlow<List<VoidRayLogEntry>> = vpnRepository.logs
    fun clear() = vpnRepository.clearLogs()
}

class GetTrafficHistoryUseCase(
    private val trafficHistoryRepository: TrafficHistoryRepository,
) {
    fun observeSessions(limit: Int = 50): Flow<List<TrafficRecord>> =
        trafficHistoryRepository.observeRecentSessions(limit)

    fun observeTotalSummary(): Flow<TrafficSummary> =
        trafficHistoryRepository.observeTotalSummary()

    fun observeSummarySince(sinceTimestampMs: Long): Flow<TrafficSummary> =
        trafficHistoryRepository.observeSummarySince(sinceTimestampMs)

    suspend fun clearHistory() = trafficHistoryRepository.clearHistory()
}
