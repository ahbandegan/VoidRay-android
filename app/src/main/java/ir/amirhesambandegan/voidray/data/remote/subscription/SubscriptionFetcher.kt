package ir.amirhesambandegan.voidray.data.remote.subscription

import ir.amirhesambandegan.voidray.BuildConfig
import ir.amirhesambandegan.voidray.core.common.AppError
import ir.amirhesambandegan.voidray.core.common.AppResult
import ir.amirhesambandegan.voidray.core.common.Constants
import ir.amirhesambandegan.voidray.core.util.FormatExtensions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.URL

data class SubscriptionFetchResponse(
    val body: String,
    val profileTitle: String? = null,
    val updateIntervalHours: Int? = null,
    val uploadUsedBytes: Long? = null,
    val downloadUsedBytes: Long? = null,
    val totalBytes: Long? = null,
    val expireTimestamp: Long? = null,
)

/**
 * Fetches remote subscription payloads over HTTPS/HTTP and parses standard
 * `Subscription-Userinfo`, `Profile-Title`, and `Profile-Update-Interval` response headers.
 */
class SubscriptionFetcher {

    suspend fun fetch(subscriptionUrl: String): AppResult<SubscriptionFetchResponse> =
        withContext(Dispatchers.IO) {
            val trimmedUrl = subscriptionUrl.trim()
            if (!trimmedUrl.startsWith("https://", ignoreCase = true) &&
                !trimmedUrl.startsWith("http://", ignoreCase = true)
            ) {
                return@withContext AppResult.Failure(
                    AppError.Validation("Subscription URL must start with http:// or https://"),
                )
            }

            var connection: HttpURLConnection? = null
            try {
                val url = URL(trimmedUrl)
                val cleanVersion = BuildConfig.VERSION_NAME.substringBefore('-').ifBlank { "1.0" }
                connection = (url.openConnection() as HttpURLConnection).apply {
                    requestMethod = "GET"
                    connectTimeout = Constants.DEFAULT_SUBSCRIPTION_TIMEOUT_MS
                    readTimeout = Constants.DEFAULT_SUBSCRIPTION_TIMEOUT_MS
                    instanceFollowRedirects = true
                    setRequestProperty("User-Agent", "VoidRay/$cleanVersion (Android)")
                    setRequestProperty("Accept", "*/*")
                }

                val code = connection.responseCode
                if (code !in 200..299) {
                    return@withContext AppResult.Failure(
                        AppError.Network(
                            message = "Subscription server returned HTTP $code",
                            httpCode = code,
                        ),
                    )
                }

                val body = BufferedReader(InputStreamReader(connection.inputStream, Charsets.UTF_8))
                    .use { it.readText() }

                if (body.isBlank()) {
                    return@withContext AppResult.Failure(
                        AppError.Network("Subscription response body is empty"),
                    )
                }

                val userInfo = parseUserInfoHeader(connection.getHeaderField("Subscription-Userinfo"))
                val rawTitle = connection.getHeaderField("Profile-Title")
                val parsedTitle = decodeProfileTitle(rawTitle)
                val interval = connection.getHeaderField("Profile-Update-Interval")
                    ?.trim()
                    ?.toIntOrNull()
                    ?.takeIf { it in 1..720 }

                AppResult.Success(
                    SubscriptionFetchResponse(
                        body = body,
                        profileTitle = parsedTitle,
                        updateIntervalHours = interval,
                        uploadUsedBytes = userInfo["upload"],
                        downloadUsedBytes = userInfo["download"],
                        totalBytes = userInfo["total"],
                        expireTimestamp = userInfo["expire"],
                    ),
                )
            } catch (t: Throwable) {
                AppResult.Failure(
                    AppError.Network(
                        message = "Failed to fetch subscription: ${t.message ?: t.javaClass.simpleName}",
                        cause = t,
                    ),
                )
            } finally {
                connection?.disconnect()
            }
        }

    internal fun parseUserInfoHeader(header: String?): Map<String, Long> {
        if (header.isNullOrBlank()) return emptyMap()
        val result = mutableMapOf<String, Long>()
        for (part in header.split(";")) {
            val kv = part.split("=", limit = 2)
            if (kv.size == 2) {
                val key = kv[0].trim().lowercase()
                val value = kv[1].trim().toLongOrNull()
                if (key.isNotEmpty() && value != null) {
                    result[key] = value
                }
            }
        }
        return result
    }

    internal fun decodeProfileTitle(header: String?): String? {
        if (header.isNullOrBlank()) return null
        val trimmed = header.trim()
        return if (trimmed.startsWith("base64:", ignoreCase = true)) {
            FormatExtensions.decodeBase64Tolerant(trimmed.substringAfter(":"))?.trim()?.takeIf { it.isNotEmpty() }
        } else {
            trimmed
        }
    }
}
