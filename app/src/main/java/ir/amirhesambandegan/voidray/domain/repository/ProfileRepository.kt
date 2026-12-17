package ir.amirhesambandegan.voidray.domain.repository

import ir.amirhesambandegan.voidray.core.common.AppResult
import ir.amirhesambandegan.voidray.domain.model.ImportResult
import ir.amirhesambandegan.voidray.domain.model.ServerProfile
import kotlinx.coroutines.flow.Flow

interface ProfileRepository {
    fun observeProfiles(): Flow<List<ServerProfile>>
    fun observeSelectedProfile(): Flow<ServerProfile?>
    suspend fun getAllProfiles(): List<ServerProfile>
    suspend fun getProfileById(profileId: String): ServerProfile?
    suspend fun getSelectedProfile(): ServerProfile?
    suspend fun saveProfile(profile: ServerProfile): AppResult<ServerProfile>
    suspend fun updateProfile(profile: ServerProfile): AppResult<ServerProfile>
    suspend fun selectProfile(profileId: String): AppResult<Unit>
    suspend fun updateLatency(profileId: String, latencyMs: Long): AppResult<Unit>
    suspend fun deleteProfile(profileId: String): AppResult<Unit>
    suspend fun deleteProfilesBySubscription(subscriptionId: String): AppResult<Unit>
    suspend fun importFromText(
        rawText: String,
        subscriptionId: String? = null,
        fallbackName: String? = null,
    ): AppResult<ImportResult>

    suspend fun replaceSubscriptionProfiles(
        subscriptionId: String,
        profiles: List<ServerProfile>,
    ): AppResult<Int>

    suspend fun exportProfile(profileId: String): AppResult<String>
    suspend fun clearAll(): AppResult<Unit>
}
