package ir.amirhesambandegan.voidray.data.repository

import ir.amirhesambandegan.voidray.data.local.database.dao.TrafficRecordDao
import ir.amirhesambandegan.voidray.data.mapper.TrafficRecordMapper
import ir.amirhesambandegan.voidray.domain.model.TrafficRecord
import ir.amirhesambandegan.voidray.domain.model.TrafficSummary
import ir.amirhesambandegan.voidray.domain.repository.TrafficHistoryRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

class TrafficHistoryRepositoryImpl(
    private val dao: TrafficRecordDao,
) : TrafficHistoryRepository {

    override fun observeRecentSessions(limit: Int): Flow<List<TrafficRecord>> =
        dao.observeRecent(limit).map { rows -> rows.map(TrafficRecordMapper::toDomain) }

    override fun observeTotalSummary(): Flow<TrafficSummary> =
        dao.observeTotalSummary().map(TrafficRecordMapper::toSummary)

    override fun observeSummarySince(sinceTimestampMs: Long): Flow<TrafficSummary> =
        dao.observeSummarySince(sinceTimestampMs).map(TrafficRecordMapper::toSummary)

    override suspend fun recordSession(record: TrafficRecord) {
        if (record.uploadBytes == 0L && record.downloadBytes == 0L && record.durationMs < 1_000L) {
            return
        }
        dao.insert(TrafficRecordMapper.toEntity(record))
    }

    override suspend fun clearHistory() {
        dao.clearAll()
    }
}
