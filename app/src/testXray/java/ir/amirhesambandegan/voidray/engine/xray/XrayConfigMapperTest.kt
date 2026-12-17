package ir.amirhesambandegan.voidray.engine.xray

import ir.amirhesambandegan.voidray.data.mapper.UniversalConfigBuilder
import ir.amirhesambandegan.voidray.data.remote.parser.ShareLinkParser
import ir.amirhesambandegan.voidray.domain.model.AppSettings
import ir.amirhesambandegan.voidray.domain.model.ProxyProtocol
import ir.amirhesambandegan.voidray.domain.model.ServerProfile
import ir.amirhesambandegan.voidray.domain.model.SplitTunnelMode
import ir.amirhesambandegan.voidray.domain.model.VpnEngineType
import ir.amirhesambandegan.voidray.engine.api.EngineConfig
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class XrayConfigMapperTest {

    private val mapper = XrayConfigMapper(UniversalConfigBuilder(ShareLinkParser()))

    private fun sampleConfig(settings: AppSettings): EngineConfig = EngineConfig(
        profile = ServerProfile(
            name = "XrayNode",
            protocol = ProxyProtocol.VLESS,
            serverAddress = "xr.example.com",
            serverPort = 443,
            engineType = VpnEngineType.XRAY,
            rawUri = "vless://11111111-2222-3333-4444-555555555555@xr.example.com:443?security=tls#XrayNode",
            rawConfig = "vless://11111111-2222-3333-4444-555555555555@xr.example.com:443?security=tls#XrayNode",
        ),
        settings = settings,
        workingDir = "/tmp/work",
        cacheDir = "/tmp/cache",
        assetDir = "/tmp/assets",
        appPackageName = "ir.amirhesambandegan.voidray.xray",
    )

    @Test
    fun `buildTunConfiguration always excludes own app package to prevent VPN loop`() {
        val tunDisabled = mapper.buildTunConfiguration(sampleConfig(AppSettings(splitTunnelMode = SplitTunnelMode.DISABLED)))
        assertTrue(tunDisabled.excludePackages.contains("ir.amirhesambandegan.voidray.xray"))
        assertTrue(tunDisabled.includePackages.isEmpty())

        val tunExclude = mapper.buildTunConfiguration(
            sampleConfig(
                AppSettings(
                    splitTunnelMode = SplitTunnelMode.EXCLUDE_APPS,
                    splitTunnelPackages = setOf("com.bank.app"),
                ),
            ),
        )
        assertTrue(tunExclude.excludePackages.contains("ir.amirhesambandegan.voidray.xray"))
        assertTrue(tunExclude.excludePackages.contains("com.bank.app"))

        val tunInclude = mapper.buildTunConfiguration(
            sampleConfig(
                AppSettings(
                    splitTunnelMode = SplitTunnelMode.INCLUDE_APPS,
                    splitTunnelPackages = setOf("com.browser.app", "ir.amirhesambandegan.voidray.xray"),
                ),
            ),
        )
        assertEquals(listOf("com.browser.app"), tunInclude.includePackages)
        assertFalse(tunInclude.includePackages.contains("ir.amirhesambandegan.voidray.xray"))
    }

    @Test
    fun `buildTunConfiguration enforces IPv6 leak block when ipv6Enabled is false and ipv6BlockLeak is true`() {
        val blocked = mapper.buildTunConfiguration(
            sampleConfig(AppSettings(ipv6Enabled = false, ipv6BlockLeak = true)),
        )
        assertTrue(blocked.ipv6Addresses.isNotEmpty())
        assertTrue(blocked.ipv6Routes.any { it.address == "::" && it.prefixLength == 0 })

        val unblocked = mapper.buildTunConfiguration(
            sampleConfig(AppSettings(ipv6Enabled = false, ipv6BlockLeak = false)),
        )
        assertTrue(unblocked.ipv6Addresses.isEmpty())
        assertTrue(unblocked.ipv6Routes.isEmpty())
    }
}
