package ir.amirhesambandegan.voidray.domain.repository

import ir.amirhesambandegan.voidray.domain.model.TrafficRecord
import ir.amirhesambandegan.voidray.domain.model.TrafficSummary
import kotlinx.coroutines.flow.Flow

interface TrafficHistoryRepository {
    fun observeRecentSessions(limit: Int = 50): Flow<List<TrafficRecord>>
    fun observeTotalSummary(): Flow<TrafficSummary>
    fun observeSummarySince(sinceTimestampMs: Long): Flow<TrafficSummary>
    suspend fun recordSession(record: TrafficRecord)
    suspend fun clearHistory()
}
