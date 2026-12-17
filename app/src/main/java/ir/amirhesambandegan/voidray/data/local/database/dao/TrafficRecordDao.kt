package ir.amirhesambandegan.voidray.data.local.database.dao

import androidx.room3.Dao
import androidx.room3.Insert
import androidx.room3.OnConflictStrategy
import androidx.room3.Query
import ir.amirhesambandegan.voidray.data.local.database.entity.TrafficRecordEntity
import kotlinx.coroutines.flow.Flow

data class TrafficSummaryProjection(
    val totalUploadBytes: Long,
    val totalDownloadBytes: Long,
    val sessionCount: Int,
)

@Dao
interface TrafficRecordDao {

    @Query("SELECT * FROM traffic_records ORDER BY started_at_ms DESC LIMIT :limit")
    fun observeRecent(limit: Int): Flow<List<TrafficRecordEntity>>

    @Query(
        """
        SELECT 
            COALESCE(SUM(upload_bytes), 0) AS totalUploadBytes,
            COALESCE(SUM(download_bytes), 0) AS totalDownloadBytes,
            COUNT(*) AS sessionCount
        FROM traffic_records
        """,
    )
    fun observeTotalSummary(): Flow<TrafficSummaryProjection>

    @Query(
        """
        SELECT 
            COALESCE(SUM(upload_bytes), 0) AS totalUploadBytes,
            COALESCE(SUM(download_bytes), 0) AS totalDownloadBytes,
            COUNT(*) AS sessionCount
        FROM traffic_records
        WHERE started_at_ms >= :sinceMs
        """,
    )
    fun observeSummarySince(sinceMs: Long): Flow<TrafficSummaryProjection>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(record: TrafficRecordEntity)

    @Query("DELETE FROM traffic_records")
    suspend fun clearAll()
}
