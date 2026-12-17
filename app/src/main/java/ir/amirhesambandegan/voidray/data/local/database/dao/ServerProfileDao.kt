package ir.amirhesambandegan.voidray.data.local.database.dao

import androidx.room3.Dao
import androidx.room3.Query
import androidx.room3.Transaction
import androidx.room3.Upsert
import ir.amirhesambandegan.voidray.data.local.database.entity.ServerProfileEntity
import kotlinx.coroutines.flow.Flow

@Dao
abstract class ServerProfileDao {

    @Query("SELECT * FROM server_profiles ORDER BY is_selected DESC, created_at DESC")
    abstract fun observeAll(): Flow<List<ServerProfileEntity>>

    @Query("SELECT * FROM server_profiles WHERE is_selected = 1 LIMIT 1")
    abstract fun observeSelected(): Flow<ServerProfileEntity?>

    @Query("SELECT * FROM server_profiles ORDER BY is_selected DESC, created_at DESC")
    abstract suspend fun getAll(): List<ServerProfileEntity>

    @Query("SELECT * FROM server_profiles WHERE id = :profileId LIMIT 1")
    abstract suspend fun getById(profileId: String): ServerProfileEntity?

    @Query("SELECT * FROM server_profiles WHERE is_selected = 1 LIMIT 1")
    abstract suspend fun getSelected(): ServerProfileEntity?

    @Query("SELECT COUNT(*) FROM server_profiles")
    abstract suspend fun count(): Int

    @Upsert
    abstract suspend fun upsert(profile: ServerProfileEntity)

    @Upsert
    abstract suspend fun upsertAll(profiles: List<ServerProfileEntity>)

    @Query("UPDATE server_profiles SET is_selected = 0")
    abstract suspend fun clearSelection()

    @Query("UPDATE server_profiles SET is_selected = 1 WHERE id = :profileId")
    abstract suspend fun markSelected(profileId: String): Int

    @Transaction
    open suspend fun selectProfileTransaction(profileId: String): Boolean {
        clearSelection()
        return markSelected(profileId) > 0
    }

    @Query("UPDATE server_profiles SET latency_ms = :latencyMs, updated_at = :updatedAt WHERE id = :profileId")
    abstract suspend fun updateLatency(profileId: String, latencyMs: Long, updatedAt: Long)

    @Query("DELETE FROM server_profiles WHERE id = :profileId")
    abstract suspend fun deleteById(profileId: String)

    @Query("DELETE FROM server_profiles WHERE subscription_id = :subscriptionId")
    abstract suspend fun deleteBySubscriptionId(subscriptionId: String)

    @Transaction
    open suspend fun replaceSubscriptionProfiles(
        subscriptionId: String,
        newProfiles: List<ServerProfileEntity>,
    ) {
        deleteBySubscriptionId(subscriptionId)
        if (newProfiles.isNotEmpty()) {
            upsertAll(newProfiles)
        }
    }

    @Query("DELETE FROM server_profiles")
    abstract suspend fun clearAll()
}
