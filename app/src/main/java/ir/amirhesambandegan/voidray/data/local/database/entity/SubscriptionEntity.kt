package ir.amirhesambandegan.voidray.data.local.database.entity

import androidx.room3.ColumnInfo
import androidx.room3.Entity
import androidx.room3.PrimaryKey

@Entity(tableName = "subscriptions")
data class SubscriptionEntity(
    @PrimaryKey
    val id: String,
    val name: String,
    @ColumnInfo(name = "url_encrypted")
    val urlEncrypted: String,
    @ColumnInfo(name = "auto_update")
    val autoUpdate: Boolean,
    @ColumnInfo(name = "update_interval_hours")
    val updateIntervalHours: Int,
    @ColumnInfo(name = "last_updated_at")
    val lastUpdatedAt: Long?,
    @ColumnInfo(name = "profile_count")
    val profileCount: Int,
    @ColumnInfo(name = "upload_used_bytes")
    val uploadUsedBytes: Long?,
    @ColumnInfo(name = "download_used_bytes")
    val downloadUsedBytes: Long?,
    @ColumnInfo(name = "total_bytes")
    val totalBytes: Long?,
    @ColumnInfo(name = "expire_timestamp")
    val expireTimestamp: Long?,
    @ColumnInfo(name = "created_at")
    val createdAt: Long,
)
