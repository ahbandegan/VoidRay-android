package ir.amirhesambandegan.voidray.core.util

import android.util.Log
import ir.amirhesambandegan.voidray.BuildConfig
import ir.amirhesambandegan.voidray.core.common.Constants
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.ArrayDeque

enum class VoidRayLogLevel(val priority: Int) {
    DEBUG(Log.DEBUG),
    INFO(Log.INFO),
    WARN(Log.WARN),
    ERROR(Log.ERROR),
}

data class VoidRayLogEntry(
    val timestampMs: Long,
    val level: VoidRayLogLevel,
    val tag: String,
    val message: String,
)

/**
 * Redacting logger that prevents credentials, UUIDs, keys, passwords, and subscription URLs
 * from leaking into Logcat or in-memory diagnostic logs.
 */
object VoidRayLogger {

    private const val ROOT_TAG = "VoidRay"
    private val lock = Any()
    private val buffer = ArrayDeque<VoidRayLogEntry>(Constants.MAX_LOG_ENTRIES)

    private val _logs = MutableStateFlow<List<VoidRayLogEntry>>(emptyList())
    val logs: StateFlow<List<VoidRayLogEntry>> = _logs.asStateFlow()

    @Volatile
    var minLevel: VoidRayLogLevel = if (BuildConfig.DEBUG) {
        VoidRayLogLevel.DEBUG
    } else {
        VoidRayLogLevel.INFO
    }

    private val uuidRegex = Regex(
        "[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}",
    )
    private val proxyUriRegex = Regex(
        "(vless|vmess|trojan|ss|hy2|hysteria2|tuic|wireguard|wg)://[^\\s\"']+",
        RegexOption.IGNORE_CASE,
    )
    private val secretKeyValueRegex = Regex(
        """(?i)(password|passwd|secret|token|private_?key|public_?key|pbk|sid|short_?id|uuid|auth|authorization|cookie)\s*[:=]\s*["']?([^"'\s,&}]+)["']?""",
    )
    private val subscriptionUrlRegex = Regex(
        """https?://[^\s"']*(sub|subscribe|token|key=)[^\s"']*""",
        RegexOption.IGNORE_CASE,
    )

    fun sanitize(raw: String): String {
        if (raw.isBlank()) return raw
        var result = raw
        result = proxyUriRegex.replace(result) { match ->
            "${match.groupValues[1]}://[REDACTED]"
        }
        result = subscriptionUrlRegex.replace(result, "[REDACTED_URL]")
        result = uuidRegex.replace(result, "[REDACTED_UUID]")
        result = secretKeyValueRegex.replace(result) { match ->
            "${match.groupValues[1]}=[REDACTED]"
        }
        return result
    }

    fun d(tag: String, message: String) = log(VoidRayLogLevel.DEBUG, tag, message)

    fun i(tag: String, message: String) = log(VoidRayLogLevel.INFO, tag, message)

    fun w(tag: String, message: String, throwable: Throwable? = null) =
        log(VoidRayLogLevel.WARN, tag, message, throwable)

    fun e(tag: String, message: String, throwable: Throwable? = null) =
        log(VoidRayLogLevel.ERROR, tag, message, throwable)

    fun clear() {
        synchronized(lock) {
            buffer.clear()
            _logs.value = emptyList()
        }
    }

    private fun log(
        level: VoidRayLogLevel,
        tag: String,
        message: String,
        throwable: Throwable? = null,
    ) {
        if (level.priority < minLevel.priority) return

        val safeMessage = sanitize(message)
        val fullTag = "$ROOT_TAG/$tag"

        runCatching {
            when (level) {
                VoidRayLogLevel.DEBUG -> Log.d(fullTag, safeMessage)
                VoidRayLogLevel.INFO -> Log.i(fullTag, safeMessage)
                VoidRayLogLevel.WARN -> if (throwable != null) {
                    Log.w(fullTag, "$safeMessage (${sanitize(throwable.message.orEmpty())})")
                } else {
                    Log.w(fullTag, safeMessage)
                }

                VoidRayLogLevel.ERROR -> if (throwable != null) {
                    Log.e(fullTag, "$safeMessage (${sanitize(throwable.message.orEmpty())})")
                } else {
                    Log.e(fullTag, safeMessage)
                }
            }
        }

        val entry = VoidRayLogEntry(
            timestampMs = System.currentTimeMillis(),
            level = level,
            tag = tag,
            message = if (throwable != null) {
                "$safeMessage: ${sanitize(throwable.message ?: throwable.javaClass.simpleName)}"
            } else {
                safeMessage
            },
        )
        synchronized(lock) {
            while (buffer.size >= Constants.MAX_LOG_ENTRIES) {
                buffer.removeFirst()
            }
            buffer.addLast(entry)
            _logs.value = buffer.toList()
        }
    }
}
