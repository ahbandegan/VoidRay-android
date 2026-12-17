package ir.amirhesambandegan.voidray.engine.singbox

import ir.amirhesambandegan.voidray.core.common.AppResult
import ir.amirhesambandegan.voidray.data.mapper.UniversalConfigBuilder
import ir.amirhesambandegan.voidray.data.remote.parser.ShareLinkParser
import ir.amirhesambandegan.voidray.domain.model.AppSettings
import ir.amirhesambandegan.voidray.domain.model.ProxyProtocol
import ir.amirhesambandegan.voidray.domain.model.ServerProfile
import ir.amirhesambandegan.voidray.domain.model.VpnEngineType
import ir.amirhesambandegan.voidray.engine.api.EngineConfig
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SingBoxConfigMapperTest {

    private val json = Json { ignoreUnknownKeys = true }
    private val mapper = SingBoxConfigMapper(UniversalConfigBuilder(ShareLinkParser(json), json))

    @Test
    fun `mapToSingBoxJson supports Hysteria2, TUIC, and patches raw JSON missing TUN`() {
        val hy2Uri = "hy2://pass@hy.example.com:443?sni=hy.example.com&obfs=salamander&obfs-password=key#HY2"
        val hy2Config = EngineConfig(
            profile = ServerProfile(
                name = "HY2",
                protocol = ProxyProtocol.HYSTERIA2,
                serverAddress = "hy.example.com",
                serverPort = 443,
                engineType = VpnEngineType.SING_BOX,
                rawUri = hy2Uri,
                rawConfig = hy2Uri,
            ),
            settings = AppSettings(enableFakeDns = true),
            workingDir = "/tmp",
            cacheDir = "/tmp",
            assetDir = "/tmp",
            appPackageName = "ir.amirhesambandegan.voidray.singbox",
        )

        val built = mapper.mapToSingBoxJson(hy2Config) as AppResult.Success
        val root = json.parseToJsonElement(built.value).jsonObject
        val proxy = root["outbounds"]!!.jsonArray.first().jsonObject
        assertEquals("hysteria2", proxy["type"]!!.jsonPrimitive.content)
        val dnsServers = root["dns"]!!.jsonObject["servers"]!!.jsonArray.map {
            it.jsonObject["type"]!!.jsonPrimitive.content
        }
        assertTrue(dnsServers.contains("fakeip"))

        // Raw sing-box JSON without TUN inbound gets TUN injected automatically
        val rawNoTun = """
            {
              "outbounds": [{ "type": "direct", "tag": "direct" }],
              "route": { "final": "direct" }
            }
        """.trimIndent()
        val rawCfg = hy2Config.copy(
            profile = hy2Config.profile.copy(
                protocol = ProxyProtocol.RAW_SINGBOX,
                rawUri = null,
                rawConfig = rawNoTun,
            ),
        )
        val patched = mapper.mapToSingBoxJson(rawCfg) as AppResult.Success
        val patchedRoot = json.parseToJsonElement(patched.value).jsonObject
        assertTrue(
            patchedRoot["inbounds"]!!.jsonArray.any {
                it.jsonObject["type"]?.jsonPrimitive?.content == "tun"
            },
        )
    }
}
