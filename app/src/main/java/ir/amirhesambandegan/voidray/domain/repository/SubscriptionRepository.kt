package ir.amirhesambandegan.voidray.domain.repository

import ir.amirhesambandegan.voidray.core.common.AppResult
import ir.amirhesambandegan.voidray.domain.model.ImportResult
import ir.amirhesambandegan.voidray.domain.model.Subscription
import kotlinx.coroutines.flow.Flow

interface SubscriptionRepository {
    fun observeSubscriptions(): Flow<List<Subscription>>
    suspend fun getAllSubscriptions(): List<Subscription>
    suspend fun getSubscriptionById(id: String): Subscription?
    suspend fun addSubscription(
        name: String,
        url: String,
        autoUpdate: Boolean = true,
        updateIntervalHours: Int = 24,
    ): AppResult<Subscription>

    suspend fun updateSubscription(subscription: Subscription): AppResult<Unit>
    suspend fun refreshSubscription(subscriptionId: String): AppResult<ImportResult>
    suspend fun refreshAllSubscriptions(): AppResult<Int>
    suspend fun deleteSubscription(subscriptionId: String, deleteProfiles: Boolean = true): AppResult<Unit>
}
