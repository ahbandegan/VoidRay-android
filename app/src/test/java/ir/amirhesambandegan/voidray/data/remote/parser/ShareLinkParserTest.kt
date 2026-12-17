package ir.amirhesambandegan.voidray.data.remote.parser

import ir.amirhesambandegan.voidray.core.common.AppResult
import ir.amirhesambandegan.voidray.core.util.FormatExtensions
import ir.amirhesambandegan.voidray.domain.model.ProxyProtocol
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ShareLinkParserTest {

    private val parser = ShareLinkParser()
    private val serializer = ShareLinkSerializer()

    @Test
    fun `parse VLESS Reality Vision URI`() {
        val uri = "vless://11111111-2222-3333-4444-555555555555@example.com:443" +
            "?encryption=none&flow=xtls-rprx-vision&security=reality&sni=www.google.com" +
            "&fp=chrome&pbk=PubKey123456&sid=abcd12&type=tcp#Germany%20Reality"

        val result = parser.parse(uri)
        assertTrue(result is AppResult.Success)
        val out = (result as AppResult.Success).value

        assertEquals(ProxyProtocol.VLESS, out.protocol)
        assertEquals("Germany Reality", out.name)
        assertEquals("example.com", out.server)
        assertEquals(443, out.port)
        assertEquals("11111111-2222-3333-4444-555555555555", out.uuid)
        assertEquals("xtls-rprx-vision", out.flow)
        assertEquals(SecurityType.REALITY, out.security)
        assertEquals("www.google.com", out.sni)
        assertEquals("chrome", out.fingerprint)
        assertEquals("PubKey123456", out.realityPublicKey)
        assertEquals("abcd12", out.realityShortId)
        assertEquals(TransportType.TCP, out.transport)
    }

    @Test
    fun `parse VMess v2rayN Base64 JSON URI`() {
        val vmessJson = """
            {
              "v": "2",
              "ps": "Finland WS",
              "add": "fi.example.net",
              "port": "8443",
              "id": "aaaaaaaa-bbbb-cccc-dddd-eeeeeeeeeeee",
              "aid": "0",
              "scy": "auto",
              "net": "ws",
              "host": "cdn.example.net",
              "path": "/ws-path",
              "tls": "tls",
              "sni": "cdn.example.net"
            }
        """.trimIndent()
        val uri = "vmess://${FormatExtensions.encodeBase64Standard(vmessJson)}"

        val result = parser.parse(uri)
        assertTrue(result is AppResult.Success)
        val out = (result as AppResult.Success).value

        assertEquals(ProxyProtocol.VMESS, out.protocol)
        assertEquals("Finland WS", out.name)
        assertEquals("fi.example.net", out.server)
        assertEquals(8443, out.port)
        assertEquals("aaaaaaaa-bbbb-cccc-dddd-eeeeeeeeeeee", out.uuid)
        assertEquals(TransportType.WS, out.transport)
        assertEquals("/ws-path", out.path)
        assertEquals("cdn.example.net", out.host)
        assertEquals(SecurityType.TLS, out.security)
    }

    @Test
    fun `parse Trojan gRPC URI`() {
        val uri = "trojan://superSecretPass@tr.example.org:443?type=grpc&serviceName=mygrpc&sni=tr.example.org&alpn=h2#Trojan%20Node"
        val result = parser.parse(uri)
        assertTrue(result is AppResult.Success)
        val out = (result as AppResult.Success).value

        assertEquals(ProxyProtocol.TROJAN, out.protocol)
        assertEquals("superSecretPass", out.password)
        assertEquals(TransportType.GRPC, out.transport)
        assertEquals("mygrpc", out.serviceName)
        assertEquals(SecurityType.TLS, out.security)
        assertEquals(listOf("h2"), out.alpn)
        assertEquals("Trojan Node", out.name)
    }

    @Test
    fun `parse Shadowsocks SIP002 and legacy URIs`() {
        val sip002User = FormatExtensions.encodeBase64UrlNoPadding("aes-256-gcm:my-pass-123")
        val sip002 = "ss://$sip002User@1.2.3.4:8388#SS%20SIP002"
        val r1 = parser.parse(sip002) as AppResult.Success
        assertEquals(ProxyProtocol.SHADOWSOCKS, r1.value.protocol)
        assertEquals("aes-256-gcm", r1.value.encryption)
        assertEquals("my-pass-123", r1.value.password)
        assertEquals("1.2.3.4", r1.value.server)
        assertEquals(8388, r1.value.port)
        assertEquals("SS SIP002", r1.value.name)

        val legacyPayload = FormatExtensions.encodeBase64Standard("chacha20-ietf-poly1305:legacyPass@[2001:db8::1]:9443")
        val legacy = "ss://$legacyPayload#IPv6%20SS"
        val r2 = parser.parse(legacy) as AppResult.Success
        assertEquals("chacha20-ietf-poly1305", r2.value.encryption)
        assertEquals("legacyPass", r2.value.password)
        assertEquals("2001:db8::1", r2.value.server)
        assertEquals(9443, r2.value.port)
    }

    @Test
    fun `parse Hysteria2 and TUIC URIs`() {
        val hy2 = "hy2://hyPass@hy.example.com:443?sni=hy.example.com&obfs=salamander&obfs-password=obfsKey&insecure=1#HY2"
        val r1 = parser.parse(hy2) as AppResult.Success
        assertEquals(ProxyProtocol.HYSTERIA2, r1.value.protocol)
        assertEquals("hyPass", r1.value.password)
        assertEquals("salamander", r1.value.obfsType)
        assertEquals("obfsKey", r1.value.obfsPassword)
        assertTrue(r1.value.allowInsecure)

        val tuic = "tuic://11111111-2222-3333-4444-555555555555:tuicPass@tuic.example.com:8443?congestion_control=bbr&udp_relay_mode=native&sni=tuic.example.com#TUIC"
        val r2 = parser.parse(tuic) as AppResult.Success
        assertEquals(ProxyProtocol.TUIC, r2.value.protocol)
        assertEquals("11111111-2222-3333-4444-555555555555", r2.value.uuid)
        assertEquals("tuicPass", r2.value.password)
        assertEquals("bbr", r2.value.congestionControl)
    }

    @Test
    fun `serialize and re-parse VLESS outbound roundtrip`() {
        val original = ProxyOutbound(
            name = "Roundtrip",
            protocol = ProxyProtocol.VLESS,
            server = "node.voidray.dev",
            port = 443,
            uuid = "11111111-2222-3333-4444-555555555555",
            transport = TransportType.WS,
            host = "ws.voidray.dev",
            path = "/ray",
            security = SecurityType.TLS,
            sni = "ws.voidray.dev",
            fingerprint = "chrome",
        )
        val uri = serializer.serialize(original)
        val reparsed = (parser.parse(uri) as AppResult.Success).value
        assertEquals(original.server, reparsed.server)
        assertEquals(original.port, reparsed.port)
        assertEquals(original.uuid, reparsed.uuid)
        assertEquals(original.transport, reparsed.transport)
        assertEquals(original.path, reparsed.path)
        assertEquals(original.sni, reparsed.sni)
    }

    @Test
    fun `reject invalid URI`() {
        assertTrue(parser.parse("not-a-valid-uri") is AppResult.Failure)
        assertTrue(parser.parse("vless://@example.com:443") is AppResult.Failure)
        assertTrue(parser.parse("vless://uuid@example.com:99999") is AppResult.Failure)
    }
}
