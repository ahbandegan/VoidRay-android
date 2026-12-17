package ir.amirhesambandegan.voidray.data.local.database.entity

import androidx.room3.ColumnInfo
import androidx.room3.Entity
import androidx.room3.Index
import androidx.room3.PrimaryKey
import ir.amirhesambandegan.voidray.domain.model.VpnEngineType

@Entity(
    tableName = "traffic_records",
    indices = [
        Index(value = ["started_at_ms"]),
        Index(value = ["profile_id"]),
    ],
)
data class TrafficRecordEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0L,
    @ColumnInfo(name = "profile_id")
    val profileId: String,
    @ColumnInfo(name = "profile_name")
    val profileName: String,
    @ColumnInfo(name = "engine_type")
    val engineType: VpnEngineType,
    @ColumnInfo(name = "started_at_ms")
    val startedAtMs: Long,
    @ColumnInfo(name = "ended_at_ms")
    val endedAtMs: Long,
    @ColumnInfo(name = "upload_bytes")
    val uploadBytes: Long,
    @ColumnInfo(name = "download_bytes")
    val downloadBytes: Long,
)
