package ir.amirhesambandegan.voidray.data.repository

import ir.amirhesambandegan.voidray.core.common.AppError
import ir.amirhesambandegan.voidray.core.common.AppResult
import ir.amirhesambandegan.voidray.core.common.runAppCatching
import ir.amirhesambandegan.voidray.data.local.database.dao.SubscriptionDao
import ir.amirhesambandegan.voidray.data.mapper.SubscriptionEntityMapper
import ir.amirhesambandegan.voidray.data.remote.parser.SubscriptionDecoder
import ir.amirhesambandegan.voidray.data.remote.subscription.SubscriptionFetcher
import ir.amirhesambandegan.voidray.domain.model.ImportResult
import ir.amirhesambandegan.voidray.domain.model.Subscription
import ir.amirhesambandegan.voidray.domain.repository.ProfileRepository
import ir.amirhesambandegan.voidray.domain.repository.SubscriptionRepository
import ir.amirhesambandegan.voidray.engine.api.VpnEngineFactory
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

class SubscriptionRepositoryImpl(
    private val dao: SubscriptionDao,
    private val mapper: SubscriptionEntityMapper,
    private val fetcher: SubscriptionFetcher,
    private val decoder: SubscriptionDecoder,
    private val profileRepository: ProfileRepository,
    private val engineFactory: VpnEngineFactory,
) : SubscriptionRepository {

    override fun observeSubscriptions(): Flow<List<Subscription>> =
        dao.observeAll().map { list -> list.mapNotNull { mapper.toDomain(it) } }

    override suspend fun getAllSubscriptions(): List<Subscription> =
        dao.getAll().mapNotNull { mapper.toDomain(it) }

    override suspend fun getSubscriptionById(id: String): Subscription? =
        dao.getById(id)?.let { mapper.toDomain(it) }

    override suspend fun addSubscription(
        name: String,
        url: String,
        autoUpdate: Boolean,
        updateIntervalHours: Int,
    ): AppResult<Subscription> {
        val cleanUrl = url.trim()
        if (!cleanUrl.startsWith("https://", ignoreCase = true) &&
            !cleanUrl.startsWith("http://", ignoreCase = true)
        ) {
            return AppResult.Failure(AppError.Validation("Subscription URL must start with http:// or https://"))
        }

        val sub = Subscription(
            name = name.trim().ifBlank { "Subscription" },
            url = cleanUrl,
            autoUpdate = autoUpdate,
            updateIntervalHours = updateIntervalHours.coerceIn(1, 720),
        )
        return runAppCatching({ AppError.Storage("Failed to save subscription", it) }) {
            val entity = mapper.toEntity(sub).getOrNull()
                ?: throw IllegalStateException("Failed to encrypt subscription URL")
            dao.upsert(entity)
            sub
        }
    }

    override suspend fun updateSubscription(subscription: Subscription): AppResult<Unit> =
        runAppCatching({ AppError.Storage("Failed to update subscription", it) }) {
            val entity = mapper.toEntity(subscription).getOrNull()
                ?: throw IllegalStateException("Failed to encrypt subscription URL")
            dao.upsert(entity)
        }

    override suspend fun refreshSubscription(subscriptionId: String): AppResult<ImportResult> {
        val sub = getSubscriptionById(subscriptionId)
            ?: return AppResult.Failure(AppError.Validation("Subscription not found"))

        val fetched = fetcher.fetch(sub.url)
        val response = fetched.getOrNull() ?: return AppResult.Failure(fetched.errorOrNull()!!)

        val decoded = decoder.decode(
            rawText = response.body,
            targetEngine = engineFactory.activeFlavorEngine,
            subscriptionId = sub.id,
            fallbackName = response.profileTitle ?: sub.name,
        )
        val batch = decoded.getOrNull() ?: return AppResult.Failure(decoded.errorOrNull()!!)

        val replaceResult = profileRepository.replaceSubscriptionProfiles(
            subscriptionId = sub.id,
            profiles = batch.profiles,
        )
        if (replaceResult is AppResult.Failure) {
            return replaceResult
        }

        val updatedSub = sub.copy(
            name = if (sub.name == "Subscription" && !response.profileTitle.isNullOrBlank()) {
                response.profileTitle
            } else {
                sub.name
            },
            updateIntervalHours = response.updateIntervalHours ?: sub.updateIntervalHours,
            lastUpdatedAt = System.currentTimeMillis(),
            profileCount = batch.profiles.size,
            uploadUsedBytes = response.uploadUsedBytes ?: sub.uploadUsedBytes,
            downloadUsedBytes = response.downloadUsedBytes ?: sub.downloadUsedBytes,
            totalBytes = response.totalBytes ?: sub.totalBytes,
            expireTimestamp = response.expireTimestamp ?: sub.expireTimestamp,
        )
        updateSubscription(updatedSub)

        return AppResult.Success(
            ImportResult(
                importedProfiles = batch.profiles,
                skippedCount = batch.skippedCount,
                warnings = batch.warnings,
            ),
        )
    }

    override suspend fun refreshAllSubscriptions(): AppResult<Int> {
        val subs = getAllSubscriptions()
        var totalImported = 0
        var lastError: AppError? = null

        for (sub in subs) {
            when (val res = refreshSubscription(sub.id)) {
                is AppResult.Success -> totalImported += res.value.importedProfiles.size
                is AppResult.Failure -> lastError = res.error
            }
        }

        return if (totalImported == 0 && lastError != null && subs.isNotEmpty()) {
            AppResult.Failure(lastError)
        } else {
            AppResult.Success(totalImported)
        }
    }

    override suspend fun deleteSubscription(
        subscriptionId: String,
        deleteProfiles: Boolean,
    ): AppResult<Unit> = runAppCatching({ AppError.Storage("Failed to delete subscription", it) }) {
        if (deleteProfiles) {
            profileRepository.deleteProfilesBySubscription(subscriptionId)
        }
        dao.deleteById(subscriptionId)
    }
}
