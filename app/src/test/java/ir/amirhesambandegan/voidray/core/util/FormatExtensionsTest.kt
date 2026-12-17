package ir.amirhesambandegan.voidray.core.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class FormatExtensionsTest {

    @Test
    fun `formatBytes formats B, KB, MB, and GB accurately`() {
        assertEquals("0 B", FormatExtensions.formatBytes(0L))
        assertEquals("0 B", FormatExtensions.formatBytes(-50L))
        assertEquals("512 B", FormatExtensions.formatBytes(512L))
        assertEquals("1.5 KB", FormatExtensions.formatBytes(1536L))
        assertEquals("2.50 MB", FormatExtensions.formatBytes((2.5 * 1024 * 1024).toLong()))
        assertEquals("1.00 GB", FormatExtensions.formatBytes(1024L * 1024L * 1024L))
    }

    @Test
    fun `formatSpeed appends per-second suffix`() {
        assertEquals("1.0 KB/s", FormatExtensions.formatSpeed(1024L))
        assertEquals("0 B/s", FormatExtensions.formatSpeed(0L))
    }

    @Test
    fun `formatDuration formats mm_ss and hh_mm_ss`() {
        assertEquals("00:00", FormatExtensions.formatDuration(0L))
        assertEquals("00:00", FormatExtensions.formatDuration(-1000L))
        assertEquals("01:05", FormatExtensions.formatDuration(65_000L))
        assertEquals("02:03:04", FormatExtensions.formatDuration(((2 * 3600) + (3 * 60) + 4) * 1000L))
    }

    @Test
    fun `decodeBase64Tolerant handles standard, URL-safe, unpadded, and multiline payloads`() {
        val sample = "vless://uuid@example.com:443?sni=test#My-Node_1"
        val std = FormatExtensions.encodeBase64Standard(sample)
        val urlNoPad = FormatExtensions.encodeBase64UrlNoPadding(sample)
        val multiline = std.chunked(8).joinToString("\n ")

        assertEquals(sample, FormatExtensions.decodeBase64Tolerant(std))
        assertEquals(sample, FormatExtensions.decodeBase64Tolerant(urlNoPad))
        assertEquals(sample, FormatExtensions.decodeBase64Tolerant(multiline))
        assertNull(FormatExtensions.decodeBase64Tolerant("   "))
    }
}
