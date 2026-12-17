package ir.amirhesambandegan.voidray.domain.usecase

import ir.amirhesambandegan.voidray.core.common.AppResult
import ir.amirhesambandegan.voidray.domain.model.AppSettings
import ir.amirhesambandegan.voidray.domain.model.ImportResult
import ir.amirhesambandegan.voidray.domain.model.Subscription
import ir.amirhesambandegan.voidray.domain.repository.SettingsRepository
import ir.amirhesambandegan.voidray.domain.repository.SubscriptionRepository
import kotlinx.coroutines.flow.Flow

class ManageSubscriptionUseCase(
    private val subscriptionRepository: SubscriptionRepository,
) {
    fun observeAll(): Flow<List<Subscription>> = subscriptionRepository.observeSubscriptions()

    suspend fun addAndRefresh(
        name: String,
        url: String,
        autoUpdate: Boolean = true,
        updateIntervalHours: Int = 24,
    ): AppResult<Subscription> {
        val added = subscriptionRepository.addSubscription(
            name = name,
            url = url,
            autoUpdate = autoUpdate,
            updateIntervalHours = updateIntervalHours,
        )
        val sub = added.getOrNull() ?: return added
        // Attempt immediate fetch; keep the subscription even if offline so user can retry.
        subscriptionRepository.refreshSubscription(sub.id)
        return AppResult.Success(subscriptionRepository.getSubscriptionById(sub.id) ?: sub)
    }

    suspend fun refresh(subscriptionId: String): AppResult<ImportResult> =
        subscriptionRepository.refreshSubscription(subscriptionId)

    suspend fun refreshAll(): AppResult<Int> =
        subscriptionRepository.refreshAllSubscriptions()

    suspend fun update(subscription: Subscription): AppResult<Unit> =
        subscriptionRepository.updateSubscription(subscription)

    suspend fun delete(subscriptionId: String, deleteProfiles: Boolean = true): AppResult<Unit> =
        subscriptionRepository.deleteSubscription(subscriptionId, deleteProfiles)
}

class ManageSettingsUseCase(
    private val settingsRepository: SettingsRepository,
) {
    fun observe(): Flow<AppSettings> = settingsRepository.observeSettings()
    suspend fun get(): AppSettings = settingsRepository.getSettings()
    suspend fun update(transform: (AppSettings) -> AppSettings) = settingsRepository.updateSettings(transform)
    suspend fun resetDefaults() = settingsRepository.resetDefaults()
}
