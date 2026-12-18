package ir.amirhesambandegan.voidray.ui.components

import ir.amirhesambandegan.voidray.core.util.FormatExtensions
import ir.amirhesambandegan.voidray.domain.model.ProxyProtocol
import ir.amirhesambandegan.voidray.domain.model.ServerProfile
import java.text.Normalizer
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs

/**
 * UI-focused formatting utilities consistent with StarRay Dark System tabular-nums guidelines.
 */
object UiFormatters {

    /**
     * Normalizes fancy Unicode mathematical bold/italic characters (e.g. `𝗧𝘂𝗿𝗸𝗲𝘆` -> `turkey`)
     * so search and country detection work seamlessly on styled subscription node names.
     */
    fun normalizeForMatch(input: String): String {
        return Normalizer.normalize(input, Normalizer.Form.NFKD).lowercase(Locale.US)
    }

    /**
     * Detects panel-generated info/announcement dummy rows (e.g. quota/update notices pointing to `1.1.1.1`).
     */
    fun isInfoNoticeProfile(profile: ServerProfile): Boolean {
        val host = profile.serverAddress.trim()
        return host in setOf("1.1.1.1", "127.0.0.1", "0.0.0.0", "localhost") || profile.serverPort <= 0
    }

    fun formatExpiryDate(expireTimestampSeconds: Long?): String? {
        if (expireTimestampSeconds == null || expireTimestampSeconds <= 0L) return null
        val millis = if (expireTimestampSeconds < 10_000_000_000L) {
            expireTimestampSeconds * 1000L
        } else {
            expireTimestampSeconds
        }
        val formatter = SimpleDateFormat("MMM d, yyyy", Locale.US)
        return formatter.format(Date(millis))
    }

    /**
     * Always formats duration as `HH:MM:SS` so the central dashboard timer never jumps width.
     */
    fun formatTimerHms(durationMs: Long): String {
        val totalSeconds = (durationMs / 1000L).coerceAtLeast(0L)
        val hours = totalSeconds / 3600L
        val minutes = (totalSeconds % 3600L) / 60L
        val seconds = totalSeconds % 60L
        return String.format(Locale.US, "%02d:%02d:%02d", hours, minutes, seconds)
    }

    /**
     * Formats cumulative durations compactly (e.g. `42h 18m` or `12m 30s`).
     */
    fun formatCompactDuration(durationMs: Long): String {
        val totalSeconds = (durationMs / 1000L).coerceAtLeast(0L)
        val hours = totalSeconds / 3600L
        val minutes = (totalSeconds % 3600L) / 60L
        val seconds = totalSeconds % 60L
        return when {
            hours > 0 -> "${hours}h ${minutes}m"
            minutes > 0 -> "${minutes}m ${seconds}s"
            else -> "${seconds}s"
        }
    }

    /**
     * Formats speed bytes/sec cleanly with consistent decimal precision.
     */
    fun formatLiveSpeed(bytesPerSecond: Long): String {
        val safe = bytesPerSecond.coerceAtLeast(0L)
        val bitsPerSec = safe * 8.0
        return when {
            safe == 0L -> "0.0 Mbps"
            bitsPerSec >= 1_000_000.0 -> String.format(Locale.US, "%.1f Mbps", bitsPerSec / 1_000_000.0)
            bitsPerSec >= 1_000.0 -> String.format(Locale.US, "%.0f Kbps", bitsPerSec / 1_000.0)
            else -> "${safe} B/s"
        }
    }

    fun formatBytes(bytes: Long): String = FormatExtensions.formatBytes(bytes)

    fun formatLatency(latencyMs: Long?): String {
        return when {
            latencyMs == null -> "-- ms"
            latencyMs < 0L -> "Timeout"
            else -> "$latencyMs ms"
        }
    }

    fun formatRelativeTime(timestampMs: Long?, nowMs: Long = System.currentTimeMillis()): String {
        if (timestampMs == null || timestampMs <= 0L) return "Not synced yet"
        val diffMs = abs(nowMs - timestampMs)
        val minutes = diffMs / 60_000L
        val hours = minutes / 60L
        val days = hours / 24L
        return when {
            minutes < 1L -> "Updated just now"
            minutes < 60L -> "Updated $minutes min ago"
            hours == 1L -> "Updated 1 hour ago"
            hours < 24L -> "Updated $hours hours ago"
            days == 1L -> "Updated 1 day ago"
            else -> "Updated $days days ago"
        }
    }

    /**
     * Extracts human-readable transport & security metadata (e.g. `Reality • TCP` or `WebSocket • TLS`)
     * from a saved profile's URI or config JSON.
     */
    fun extractTransportSummary(profile: ServerProfile): String {
        val source = (profile.rawUri.orEmpty() + " " + profile.rawConfig).lowercase(Locale.US)
        val parts = mutableListOf<String>()

        when {
            "reality" in source -> parts.add("Reality")
            "xtls" in source -> parts.add("XTLS")
            "\"tls\"" in source || "security=tls" in source || "tls=1" in source -> parts.add("TLS")
            profile.protocol == ProxyProtocol.SHADOWSOCKS && "2022" in source -> parts.add("AEAD-2022")
            profile.protocol == ProxyProtocol.WIREGUARD -> parts.add("Noise")
            profile.protocol == ProxyProtocol.HYSTERIA2 -> parts.add("QUIC")
            profile.protocol == ProxyProtocol.TUIC -> parts.add("QUIC")
        }

        when {
            "type=ws" in source || "\"ws\"" in source || "websocket" in source -> parts.add("WebSocket")
            "type=grpc" in source || "\"grpc\"" in source -> parts.add("gRPC")
            "type=xhttp" in source || "splithttp" in source -> parts.add("XHTTP")
            "type=httpupgrade" in source || "httpupgrade" in source -> parts.add("HTTPUpgrade")
            "type=h2" in source || "\"http\"" in source -> parts.add("HTTP/2")
            "type=kcp" in source || "\"mkcp\"" in source -> parts.add("mKCP")
            profile.protocol == ProxyProtocol.WIREGUARD ||
                profile.protocol == ProxyProtocol.HYSTERIA2 ||
                profile.protocol == ProxyProtocol.TUIC -> parts.add("UDP")
            "type=tcp" in source || "\"tcp\"" in source -> parts.add("TCP")
        }

        if (parts.isEmpty()) {
            return when (profile.protocol) {
                ProxyProtocol.VLESS -> "TCP"
                ProxyProtocol.VMESS -> "Auto"
                ProxyProtocol.TROJAN -> "TLS • TCP"
                ProxyProtocol.SHADOWSOCKS -> "Encrypted"
                ProxyProtocol.HYSTERIA2 -> "QUIC • UDP"
                ProxyProtocol.TUIC -> "QUIC • UDP"
                ProxyProtocol.WIREGUARD -> "UDP"
                ProxyProtocol.SOCKS -> "SOCKS5"
                ProxyProtocol.HTTP -> "HTTP"
                ProxyProtocol.RAW_SINGBOX -> "Custom sing-box"
                ProxyProtocol.RAW_XRAY -> "Custom Xray"
                ProxyProtocol.UNKNOWN -> "Custom"
            }
        }
        return parts.distinct().take(2).joinToString(" • ")
    }

    /**
     * Infers a clean country label from profile name or host (or returns the server host as fallback).
     */
    fun inferLocationSubtitle(profile: ServerProfile): String {
        val country = CountryCode.detect(profile.name, profile.serverAddress)
        return country?.displayName ?: profile.serverAddress.ifBlank { profile.protocol.displayName }
    }
}

enum class CountryCode(
    val iso2: String,
    val displayName: String,
    private val keywords: List<String>,
) {
    DE("DE", "Germany", listOf("🇩🇪", "germany", "frankfurt", "berlin", "munich", "nuremberg", "falkenstein", "de-", ".de")),
    NL("NL", "Netherlands", listOf("🇳🇱", "netherlands", "amsterdam", "rotterdam", "holland", "nl-", ".nl")),
    GB("GB", "United Kingdom", listOf("🇬🇧", "united kingdom", "london", "manchester", "britain", "uk-", ".uk", "gb-")),
    US("US", "United States", listOf("🇺🇸", "united states", "new york", "los angeles", "dallas", "miami", "seattle", "chicago", "ashburn", "silicon", "usa", "us-")),
    SG("SG", "Singapore", listOf("🇸🇬", "singapore", "sg-", ".sg")),
    JP("JP", "Japan", listOf("🇯🇵", "japan", "tokyo", "osaka", "jp-", ".jp")),
    FR("FR", "France", listOf("🇫🇷", "france", "paris", "marseille", "fr-", ".fr")),
    CA("CA", "Canada", listOf("🇨🇦", "canada", "toronto", "montreal", "vancouver", "ca-")),
    TR("TR", "Turkey", listOf("🇹🇷", "turkey", "istanbul", "ankara", "tr-", ".tr")),
    FI("FI", "Finland", listOf("🇫🇮", "finland", "helsinki", "fi-", ".fi")),
    SE("SE", "Sweden", listOf("🇸🇪", "sweden", "stockholm", "se-", ".se")),
    CH("CH", "Switzerland", listOf("🇨🇭", "switzerland", "zurich", "geneva", "ch-", ".ch")),
    AE("AE", "United Arab Emirates", listOf("🇦🇪", "dubai", "uae", "emirates", "ae-")),
    AU("AU", "Australia", listOf("🇦🇺", "australia", "sydney", "melbourne", "au-")),
    HK("HK", "Hong Kong", listOf("🇭🇰", "hong kong", "hongkong", "hk-")),
    KR("KR", "South Korea", listOf("🇰🇷", "korea", "seoul", "kr-")),
    IR("IR", "Iran", listOf("🇮🇷", "iran", "tehran", "ir-"));

    companion object {
        fun detect(name: String, host: String): CountryCode? {
            val haystack = UiFormatters.normalizeForMatch("$name $host")
            return entries.firstOrNull { country ->
                country.keywords.any { keyword -> keyword in haystack }
            }
        }
    }
}
