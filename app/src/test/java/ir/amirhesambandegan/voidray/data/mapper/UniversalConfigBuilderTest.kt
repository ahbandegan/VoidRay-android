package ir.amirhesambandegan.voidray.data.mapper

import ir.amirhesambandegan.voidray.core.common.AppResult
import ir.amirhesambandegan.voidray.data.remote.parser.ShareLinkParser
import ir.amirhesambandegan.voidray.domain.model.AppSettings
import ir.amirhesambandegan.voidray.domain.model.ProxyProtocol
import ir.amirhesambandegan.voidray.domain.model.ServerProfile
import ir.amirhesambandegan.voidray.domain.model.SplitTunnelMode
import ir.amirhesambandegan.voidray.domain.model.VpnEngineType
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class UniversalConfigBuilderTest {

    private val json = Json { ignoreUnknownKeys = true }
    private val builder = UniversalConfigBuilder(ShareLinkParser(json), json)

    private val sampleVlessUri =
        "vless://11111111-2222-3333-4444-555555555555@node.example.com:443" +
            "?encryption=none&security=reality&sni=www.cloudflare.com&fp=chrome&pbk=pubKeyXYZ&sid=01ab&flow=xtls-rprx-vision&type=tcp#TestNode"

    @Test
    fun `buildSingBoxJson creates valid sing-box 1_14 schema with tun, modern dns, and route actions`() {
        val profile = ServerProfile(
            name = "TestNode",
            protocol = ProxyProtocol.VLESS,
            serverAddress = "node.example.com",
            serverPort = 443,
            engineType = VpnEngineType.SING_BOX,
            rawUri = sampleVlessUri,
            rawConfig = sampleVlessUri,
        )
        val settings = AppSettings(
            ipv6Enabled = true,
            bypassLan = true,
            dnsPrimary = "1.1.1.1",
            mtu = 1420,
            splitTunnelMode = SplitTunnelMode.EXCLUDE_APPS,
            splitTunnelPackages = setOf("com.example.bank"),
        )

        val result = builder.buildSingBoxJson(profile, settings, "ir.amirhesambandegan.voidray.singbox")
        assertTrue(result is AppResult.Success)

        val root = json.parseToJsonElement((result as AppResult.Success).value).jsonObject

        // TUN inbound checks
        val tun = root["inbounds"]!!.jsonArray.first().jsonObject
        assertEquals("tun", tun["type"]!!.jsonPrimitive.content)
        assertEquals("gvisor", tun["stack"]!!.jsonPrimitive.content)
        assertEquals("1420", tun["mtu"]!!.jsonPrimitive.content)
        val addresses = tun["address"]!!.jsonArray.map { it.jsonPrimitive.content }
        assertEquals(2, addresses.size) // IPv4 + IPv6
        val excluded = tun["exclude_package"]!!.jsonArray.map { it.jsonPrimitive.content }
        assertTrue(excluded.contains("ir.amirhesambandegan.voidray.singbox"))
        assertTrue(excluded.contains("com.example.bank"))

        // Route checks (sing-box 1.14 rules)
        val route = root["route"]!!.jsonObject
        assertEquals("local-dns", route["default_domain_resolver"]!!.jsonPrimitive.content)
        val actions = route["rules"]!!.jsonArray.mapNotNull { it.jsonObject["action"]?.jsonPrimitive?.content }
        assertTrue(actions.contains("sniff"))
        assertTrue(actions.contains("hijack-dns"))

        // Outbound Reality check
        val proxy = root["outbounds"]!!.jsonArray.first().jsonObject
        assertEquals("vless", proxy["type"]!!.jsonPrimitive.content)
        assertEquals("xtls-rprx-vision", proxy["flow"]!!.jsonPrimitive.content)
        val reality = proxy["tls"]!!.jsonObject["reality"]!!.jsonObject
        assertEquals("pubKeyXYZ", reality["public_key"]!!.jsonPrimitive.content)
    }

    @Test
    fun `buildXrayJson injects native tun inbound, env xray_tun_fd, and libxray conntrack`() {
        val profile = ServerProfile(
            name = "TestNode",
            protocol = ProxyProtocol.VLESS,
            serverAddress = "node.example.com",
            serverPort = 443,
            engineType = VpnEngineType.XRAY,
            rawUri = sampleVlessUri,
            rawConfig = sampleVlessUri,
        )
        val settings = AppSettings(
            ipv6Enabled = false,
            bypassLan = true,
            dnsPrimary = "1.1.1.1",
            mtu = 1500,
        )

        val result = builder.buildXrayJson(
            profile = profile,
            settings = settings,
            tunFd = 42,
            assetDir = "/data/user/0/voidray/files/xray_assets",
        )
        assertTrue(result is AppResult.Success)

        val root = json.parseToJsonElement((result as AppResult.Success).value).jsonObject

        // Env checks
        val env = root["env"]!!.jsonObject
        assertEquals("42", env["xray.tun.fd"]!!.jsonPrimitive.content)
        assertEquals("true", env["libxray.conntrack"]!!.jsonPrimitive.content)
        assertEquals("/data/user/0/voidray/files/xray_assets", env["xray.location.asset"]!!.jsonPrimitive.content)

        // Native TUN inbound check
        val tun = root["inbounds"]!!.jsonArray.first().jsonObject
        assertEquals("tun", tun["protocol"]!!.jsonPrimitive.content)
        assertEquals("1500", tun["settings"]!!.jsonObject["mtu"]!!.jsonPrimitive.content)

        // Outbound Reality check
        val proxy = root["outbounds"]!!.jsonArray.first().jsonObject
        assertEquals("vless", proxy["protocol"]!!.jsonPrimitive.content)
        val stream = proxy["streamSettings"]!!.jsonObject
        assertEquals("reality", stream["security"]!!.jsonPrimitive.content)
        assertEquals("pubKeyXYZ", stream["realitySettings"]!!.jsonObject["publicKey"]!!.jsonPrimitive.content)
        assertNotNull(root["stats"])
    }

    @Test
    fun `buildXrayJson rejects Hysteria2 with clear message`() {
        val hy2Uri = "hysteria2://secret@hy.example.com:443?sni=hy.example.com#HY2"
        val profile = ServerProfile(
            name = "HY2",
            protocol = ProxyProtocol.HYSTERIA2,
            serverAddress = "hy.example.com",
            serverPort = 443,
            engineType = VpnEngineType.XRAY,
            rawUri = hy2Uri,
            rawConfig = hy2Uri,
        )

        val res = builder.buildXrayJson(profile, AppSettings(), tunFd = 10, assetDir = "")
        assertTrue(res is AppResult.Failure)
    }
}
