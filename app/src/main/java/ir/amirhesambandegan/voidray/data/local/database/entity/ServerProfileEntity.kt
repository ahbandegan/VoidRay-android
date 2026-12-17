package ir.amirhesambandegan.voidray.data.local.database.entity

import androidx.room3.ColumnInfo
import androidx.room3.Entity
import androidx.room3.Index
import androidx.room3.PrimaryKey
import ir.amirhesambandegan.voidray.domain.model.ProxyProtocol
import ir.amirhesambandegan.voidray.domain.model.VpnEngineType

@Entity(
    tableName = "server_profiles",
    indices = [
        Index(value = ["subscription_id"]),
        Index(value = ["is_selected"]),
    ],
)
data class ServerProfileEntity(
    @PrimaryKey
    val id: String,
    val name: String,
    val protocol: ProxyProtocol,
    @ColumnInfo(name = "server_address")
    val serverAddress: String,
    @ColumnInfo(name = "server_port")
    val serverPort: Int,
    @ColumnInfo(name = "engine_type")
    val engineType: VpnEngineType,
    @ColumnInfo(name = "raw_uri_encrypted")
    val rawUriEncrypted: String?,
    @ColumnInfo(name = "raw_config_encrypted")
    val rawConfigEncrypted: String,
    @ColumnInfo(name = "subscription_id")
    val subscriptionId: String?,
    @ColumnInfo(name = "latency_ms")
    val latencyMs: Long?,
    @ColumnInfo(name = "is_selected")
    val isSelected: Boolean,
    @ColumnInfo(name = "created_at")
    val createdAt: Long,
    @ColumnInfo(name = "updated_at")
    val updatedAt: Long,
)
