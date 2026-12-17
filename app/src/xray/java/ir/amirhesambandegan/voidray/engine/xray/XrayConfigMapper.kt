package ir.amirhesambandegan.voidray.engine.xray

import ir.amirhesambandegan.voidray.core.common.AppResult
import ir.amirhesambandegan.voidray.core.common.Constants
import ir.amirhesambandegan.voidray.data.mapper.UniversalConfigBuilder
import ir.amirhesambandegan.voidray.domain.model.AppSettings
import ir.amirhesambandegan.voidray.domain.model.ServerProfile
import ir.amirhesambandegan.voidray.domain.model.SplitTunnelMode
import ir.amirhesambandegan.voidray.engine.api.CidrAddress
import ir.amirhesambandegan.voidray.engine.api.EngineConfig
import ir.amirhesambandegan.voidray.engine.api.TunConfiguration

class XrayConfigMapper(
    private val configBuilder: UniversalConfigBuilder,
) {

    fun buildXrayJson(
        config: EngineConfig,
        tunFd: Int?,
    ): AppResult<String> {
        return configBuilder.buildXrayJson(
            profile = config.profile,
            settings = config.settings,
            tunFd = tunFd,
            assetDir = config.assetDir,
        )
    }

    fun buildValidationJson(
        profile: ServerProfile,
        settings: AppSettings,
        assetDir: String,
    ): AppResult<String> {
        return configBuilder.buildXrayJson(
            profile = profile,
            settings = settings,
            tunFd = null,
            assetDir = assetDir,
        )
    }

    fun buildTunConfiguration(config: EngineConfig): TunConfiguration {
        val settings = config.settings
        val primaryDns = settings.dnsPrimary.ifBlank { Constants.DEFAULT_DNS_PRIMARY }
        val secondaryDns = settings.dnsSecondary.ifBlank { Constants.DEFAULT_DNS_SECONDARY }
        val dnsList = buildList {
            add(primaryDns)
            if (secondaryDns != primaryDns) add(secondaryDns)
        }

        val includePackages = when (settings.splitTunnelMode) {
            SplitTunnelMode.INCLUDE_APPS -> settings.splitTunnelPackages
                .filter { it != config.appPackageName }
            else -> emptyList()
        }

        val excludePackages = when (settings.splitTunnelMode) {
            SplitTunnelMode.INCLUDE_APPS -> emptyList()
            SplitTunnelMode.EXCLUDE_APPS -> (settings.splitTunnelPackages + config.appPackageName).toList()
            SplitTunnelMode.DISABLED -> listOf(config.appPackageName)
        }

        val ipv6Addresses = if (settings.ipv6Enabled || settings.ipv6BlockLeak) {
            listOf(CidrAddress(Constants.XRAY_TUN_IPV6_ADDRESS, Constants.XRAY_TUN_IPV6_PREFIX))
        } else {
            emptyList()
        }

        val ipv6Routes = if (settings.ipv6Enabled || settings.ipv6BlockLeak) {
            listOf(CidrAddress("::", 0))
        } else {
            emptyList()
        }

        val ipv4Excludes = if (settings.bypassLan) {
            Constants.PRIVATE_IPV4_CIDRS.mapNotNull { CidrAddress.parse(it) }
        } else {
            emptyList()
        }

        val ipv6Excludes = if (settings.bypassLan && settings.ipv6Enabled) {
            Constants.PRIVATE_IPV6_CIDRS.mapNotNull { CidrAddress.parse(it) }
        } else {
            emptyList()
        }

        return TunConfiguration(
            sessionName = Constants.VPN_SESSION_NAME,
            mtu = settings.validatedMtu(),
            ipv4Addresses = listOf(CidrAddress(Constants.XRAY_TUN_IPV4_ADDRESS, Constants.XRAY_TUN_IPV4_PREFIX)),
            ipv6Addresses = ipv6Addresses,
            ipv4Routes = listOf(CidrAddress("0.0.0.0", 0)),
            ipv4ExcludeRoutes = ipv4Excludes,
            ipv6Routes = ipv6Routes,
            ipv6ExcludeRoutes = ipv6Excludes,
            dnsServers = dnsList,
            includePackages = includePackages,
            excludePackages = excludePackages,
            allowBypass = false,
            isMetered = false,
        )
    }
}
