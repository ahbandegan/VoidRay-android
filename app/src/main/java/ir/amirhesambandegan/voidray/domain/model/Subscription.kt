package ir.amirhesambandegan.voidray.domain.model

import ir.amirhesambandegan.voidray.core.common.Constants
import java.util.UUID

data class Subscription(
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    val url: String,
    val autoUpdate: Boolean = true,
    val updateIntervalHours: Int = Constants.DEFAULT_SUBSCRIPTION_UPDATE_INTERVAL_HOURS,
    val lastUpdatedAt: Long? = null,
    val profileCount: Int = 0,
    val uploadUsedBytes: Long? = null,
    val downloadUsedBytes: Long? = null,
    val totalBytes: Long? = null,
    val expireTimestamp: Long? = null,
    val createdAt: Long = System.currentTimeMillis(),
) {
    val usedBytes: Long?
        get() = if (uploadUsedBytes != null || downloadUsedBytes != null) {
            (uploadUsedBytes ?: 0L) + (downloadUsedBytes ?: 0L)
        } else {
            null
        }

    val remainingBytes: Long?
        get() {
            val total = totalBytes ?: return null
            val used = usedBytes ?: 0L
            return (total - used).coerceAtLeast(0L)
        }
}
