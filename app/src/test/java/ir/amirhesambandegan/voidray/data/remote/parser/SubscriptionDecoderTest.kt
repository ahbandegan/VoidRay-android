package ir.amirhesambandegan.voidray.data.remote.parser

import ir.amirhesambandegan.voidray.core.common.AppResult
import ir.amirhesambandegan.voidray.core.util.FormatExtensions
import ir.amirhesambandegan.voidray.domain.model.ProxyProtocol
import ir.amirhesambandegan.voidray.domain.model.VpnEngineType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SubscriptionDecoderTest {

    private val decoder = SubscriptionDecoder(ShareLinkParser())

    @Test
    fun `decode Base64 multi-line subscription payload`() {
        val rawLinks = listOf(
            "vless://11111111-2222-3333-4444-555555555555@de.example.com:443?security=tls&type=ws#DE",
            "trojan://pass123@nl.example.com:443?sni=nl.example.com#NL",
            "invalid-line-should-be-skipped",
        ).joinToString("\n")
        val b64 = FormatExtensions.encodeBase64Standard(rawLinks)

        val res = decoder.decode(b64, VpnEngineType.SING_BOX, subscriptionId = "sub-1")
        assertTrue(res is AppResult.Success)
        val batch = (res as AppResult.Success).value

        assertEquals(2, batch.profiles.size)
        assertEquals(1, batch.skippedCount)
        assertEquals("DE", batch.profiles[0].name)
        assertEquals("NL", batch.profiles[1].name)
        assertEquals("sub-1", batch.profiles[0].subscriptionId)
        assertEquals(VpnEngineType.SING_BOX, batch.profiles[0].engineType)
    }

    @Test
    fun `detect raw sing-box JSON config`() {
        val rawJson = """
            {
              "route": { "final": "proxy" },
              "outbounds": [
                { "type": "vless", "tag": "proxy", "server": "sb.example.com", "server_port": 443, "uuid": "abc" }
              ]
            }
        """.trimIndent()

        val res = decoder.decode(rawJson, VpnEngineType.XRAY, fallbackName = "My SingBox") as AppResult.Success
        assertEquals(1, res.value.profiles.size)
        val profile = res.value.profiles.first()
        assertEquals(VpnEngineType.SING_BOX, profile.engineType)
        assertEquals(ProxyProtocol.RAW_SINGBOX, profile.protocol)
        assertEquals("sb.example.com", profile.serverAddress)
        assertEquals(443, profile.serverPort)
        assertEquals("My SingBox", profile.name)
    }

    @Test
    fun `detect raw Xray JSON config`() {
        val rawJson = """
            {
              "routing": { "domainStrategy": "AsIs" },
              "outbounds": [
                {
                  "protocol": "vless",
                  "tag": "proxy",
                  "settings": {
                    "vnext": [{ "address": "xr.example.com", "port": 8443, "users": [{ "id": "abc", "encryption": "none" }] }]
                  }
                }
              ]
            }
        """.trimIndent()

        val res = decoder.decode(rawJson, VpnEngineType.SING_BOX) as AppResult.Success
        val profile = res.value.profiles.first()
        assertEquals(VpnEngineType.XRAY, profile.engineType)
        assertEquals(ProxyProtocol.RAW_XRAY, profile.protocol)
        assertEquals("xr.example.com", profile.serverAddress)
        assertEquals(8443, profile.serverPort)
    }
}
