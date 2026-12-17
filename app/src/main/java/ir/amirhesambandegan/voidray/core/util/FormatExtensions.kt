package ir.amirhesambandegan.voidray.core.util

import java.util.Locale
import kotlin.io.encoding.Base64
import kotlin.io.encoding.ExperimentalEncodingApi

@OptIn(ExperimentalEncodingApi::class)
object FormatExtensions {

    private val urlSafeNoPadEncoder = Base64.UrlSafe.withPadding(Base64.PaddingOption.ABSENT)
    private val tolerantDecoder = Base64.Default.withPadding(Base64.PaddingOption.PRESENT_OPTIONAL)

    fun formatBytes(bytes: Long): String {
        val safe = bytes.coerceAtLeast(0L)
        return when {
            safe < 1024L -> "$safe B"
            safe < 1024L * 1024L -> String.format(Locale.US, "%.1f KB", safe / 1024.0)
            safe < 1024L * 1024L * 1024L -> String.format(Locale.US, "%.2f MB", safe / (1024.0 * 1024.0))
            else -> String.format(Locale.US, "%.2f GB", safe / (1024.0 * 1024.0 * 1024.0))
        }
    }

    fun formatSpeed(bytesPerSecond: Long): String = "${formatBytes(bytesPerSecond)}/s"

    fun formatDuration(durationMs: Long): String {
        val totalSeconds = (durationMs / 1000L).coerceAtLeast(0L)
        val hours = totalSeconds / 3600L
        val minutes = (totalSeconds % 3600L) / 60L
        val seconds = totalSeconds % 60L
        return if (hours > 0) {
            String.format(Locale.US, "%02d:%02d:%02d", hours, minutes, seconds)
        } else {
            String.format(Locale.US, "%02d:%02d", minutes, seconds)
        }
    }

    /**
     * Tolerant Base64 decoder supporting standard, URL-safe, unpadded, and whitespace-containing input.
     * Compatible with Android API 24+ and pure JVM unit tests.
     */
    fun decodeBase64Tolerant(input: String): String? {
        val cleaned = input.trim().replace("\r", "").replace("\n", "").replace(" ", "")
        if (cleaned.isEmpty()) return null
        val normalized = cleaned.replace('-', '+').replace('_', '/')
        return runCatching {
            String(tolerantDecoder.decode(normalized), Charsets.UTF_8)
        }.getOrNull()
    }

    fun encodeBase64Standard(input: String): String {
        return Base64.Default.encode(input.toByteArray(Charsets.UTF_8))
    }

    fun encodeBase64UrlNoPadding(input: String): String {
        return urlSafeNoPadEncoder.encode(input.toByteArray(Charsets.UTF_8))
    }
}
