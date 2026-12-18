package ir.amirhesambandegan.voidray.data.repository

import ir.amirhesambandegan.voidray.core.common.AppError
import ir.amirhesambandegan.voidray.core.common.AppResult
import ir.amirhesambandegan.voidray.core.common.runAppCatching
import ir.amirhesambandegan.voidray.data.local.database.dao.ServerProfileDao
import ir.amirhesambandegan.voidray.data.mapper.ProfileEntityMapper
import ir.amirhesambandegan.voidray.data.remote.parser.SubscriptionDecoder
import ir.amirhesambandegan.voidray.domain.model.ImportResult
import ir.amirhesambandegan.voidray.domain.model.ServerProfile
import ir.amirhesambandegan.voidray.domain.repository.ProfileRepository
import ir.amirhesambandegan.voidray.engine.api.VpnEngineFactory
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

class ProfileRepositoryImpl(
    private val dao: ServerProfileDao,
    private val mapper: ProfileEntityMapper,
    private val decoder: SubscriptionDecoder,
    private val engineFactory: VpnEngineFactory,
) : ProfileRepository {

    override fun observeProfiles(): Flow<List<ServerProfile>> =
        dao.observeAll().map { list -> list.mapNotNull { mapper.toDomain(it) } }

    override fun observeSelectedProfile(): Flow<ServerProfile?> =
        dao.observeSelected().map { entity -> entity?.let { mapper.toDomain(it) } }

    override suspend fun getAllProfiles(): List<ServerProfile> =
        dao.getAll().mapNotNull { mapper.toDomain(it) }

    override suspend fun getProfileById(profileId: String): ServerProfile? =
        dao.getById(profileId)?.let { mapper.toDomain(it) }

    override suspend fun getSelectedProfile(): ServerProfile? =
        dao.getSelected()?.let { mapper.toDomain(it) }

    override suspend fun saveProfile(profile: ServerProfile): AppResult<ServerProfile> =
        runAppCatching({ AppError.Storage("Failed to save profile", it) }) {
            val shouldSelect = profile.isSelected || dao.count() == 0
            val toSave = profile.copy(
                isSelected = shouldSelect,
                updatedAt = System.currentTimeMillis(),
            )
            val entity = mapper.toEntity(toSave).getOrNull()
                ?: throw IllegalStateException("Failed to encrypt profile")
            if (shouldSelect) {
                dao.clearSelection()
            }
            dao.upsert(entity)
            toSave
        }

    override suspend fun updateProfile(profile: ServerProfile): AppResult<ServerProfile> =
        runAppCatching({ AppError.Storage("Failed to update profile", it) }) {
            val updated = profile.copy(updatedAt = System.currentTimeMillis())
            val entity = mapper.toEntity(updated).getOrNull()
                ?: throw IllegalStateException("Failed to encrypt profile")
            dao.upsert(entity)
            updated
        }

    override suspend fun selectProfile(profileId: String): AppResult<Unit> =
        runAppCatching({ AppError.Storage("Failed to select profile", it) }) {
            val found = dao.selectProfileTransaction(profileId)
            if (!found) {
                throw IllegalArgumentException("Profile not found")
            }
        }

    override suspend fun updateLatency(profileId: String, latencyMs: Long): AppResult<Unit> =
        runAppCatching({ AppError.Storage("Failed to update latency", it) }) {
            dao.updateLatency(profileId, latencyMs, System.currentTimeMillis())
        }

    override suspend fun deleteProfile(profileId: String): AppResult<Unit> =
        runAppCatching({ AppError.Storage("Failed to delete profile", it) }) {
            val wasSelected = dao.getById(profileId)?.isSelected == true
            dao.deleteById(profileId)
            if (wasSelected) {
                val next = dao.getAll().firstOrNull()
                if (next != null) {
                    dao.selectProfileTransaction(next.id)
                }
            }
        }

    override suspend fun deleteProfilesBySubscription(subscriptionId: String): AppResult<Unit> =
        runAppCatching({ AppError.Storage("Failed to delete subscription profiles", it) }) {
            dao.deleteBySubscriptionId(subscriptionId)
            if (dao.getSelected() == null) {
                dao.getAll().firstOrNull()?.let { dao.selectProfileTransaction(it.id) }
            }
        }

    override suspend fun importFromText(
        rawText: String,
        subscriptionId: String?,
        fallbackName: String?,
    ): AppResult<ImportResult> {
        val decoded = decoder.decode(
            rawText = rawText,
            targetEngine = engineFactory.activeFlavorEngine,
            subscriptionId = subscriptionId,
            fallbackName = fallbackName,
        )
        val batch = decoded.getOrNull() ?: return AppResult.Failure(decoded.errorOrNull()!!)

        return runAppCatching({ AppError.Storage("Failed to persist imported profiles", it) }) {
            val hadSelection = dao.getSelected() != null
            val preferredIdx = batch.profiles.indexOfFirst { !isLikelyInfoBannerProfile(it) }
                .takeIf { it >= 0 } ?: 0
            val prepared = batch.profiles.mapIndexed { index, profile ->
                profile.copy(isSelected = !hadSelection && index == preferredIdx)
            }
            val entities = prepared.map { profile ->
                mapper.toEntity(profile).getOrNull()
                    ?: throw IllegalStateException("Failed to encrypt imported profile")
            }
            dao.upsertAll(entities)
            ImportResult(
                importedProfiles = prepared,
                skippedCount = batch.skippedCount,
                warnings = batch.warnings,
            )
        }
    }

    override suspend fun replaceSubscriptionProfiles(
        subscriptionId: String,
        profiles: List<ServerProfile>,
    ): AppResult<Int> = runAppCatching({ AppError.Storage("Failed to replace subscription profiles", it) }) {
        val prevSelected = dao.getSelected()
        val prevWasFromThisSub = prevSelected?.subscriptionId == subscriptionId
        val selectedByName = prevSelected?.name

        var matchedSelection = false
        val prepared = profiles.map { profile ->
            val selectThis = prevWasFromThisSub && !matchedSelection &&
                selectedByName != null && profile.name == selectedByName
            if (selectThis) matchedSelection = true
            profile.copy(subscriptionId = subscriptionId, isSelected = selectThis)
        }

        val finalProfiles = if (!matchedSelection && prevSelected == null && prepared.isNotEmpty()) {
            val preferredIdx = prepared.indexOfFirst { !isLikelyInfoBannerProfile(it) }
                .takeIf { it >= 0 } ?: 0
            prepared.mapIndexed { idx, p -> p.copy(isSelected = idx == preferredIdx) }
        } else {
            prepared
        }

        val entities = finalProfiles.map { profile ->
            mapper.toEntity(profile).getOrNull()
                ?: throw IllegalStateException("Failed to encrypt subscription profile")
        }
        dao.replaceSubscriptionProfiles(subscriptionId, entities)

        if (dao.getSelected() == null) {
            val all = dao.getAll()
            val preferred = all.firstOrNull { entity ->
                val domain = mapper.toDomain(entity)
                domain != null && !isLikelyInfoBannerProfile(domain)
            } ?: all.firstOrNull()
            preferred?.let { dao.selectProfileTransaction(it.id) }
        }
        entities.size
    }

    override suspend fun exportProfile(profileId: String): AppResult<String> {
        val profile = getProfileById(profileId)
            ?: return AppResult.Failure(AppError.Validation("Profile not found"))
        val exported = profile.rawUri?.takeIf { it.isNotBlank() } ?: profile.rawConfig
        return AppResult.Success(exported)
    }

    override suspend fun clearAll(): AppResult<Unit> =
        runAppCatching({ AppError.Storage("Failed to clear profiles", it) }) {
            dao.clearAll()
        }

    private fun isLikelyInfoBannerProfile(profile: ServerProfile): Boolean {
        val host = profile.serverAddress.trim()
        return host in setOf("1.1.1.1", "127.0.0.1", "0.0.0.0", "localhost") || profile.serverPort <= 0
    }
}
