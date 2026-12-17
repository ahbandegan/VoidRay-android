package ir.amirhesambandegan.voidray.domain.model

import ir.amirhesambandegan.voidray.core.common.Constants

enum class SplitTunnelMode {
    DISABLED,
    EXCLUDE_APPS,
    INCLUDE_APPS,
}

enum class RoutingMode {
    GLOBAL,
    BYPASS_LAN,
    BYPASS_LAN_AND_LOCAL_DOMAINS,
}

enum class LogLevelPreference {
    ERROR,
    WARN,
    INFO,
    DEBUG,
}

data class AppSettings(
    val selectedEngine: VpnEngineType = VpnEngineType.SING_BOX,
    val autoConnectOnBoot: Boolean = false,
    val reconnectOnNetworkChange: Boolean = true,
    val ipv6Enabled: Boolean = false,
    val ipv6BlockLeak: Boolean = true,
    val bypassLan: Boolean = true,
    val dnsPrimary: String = Constants.DEFAULT_DNS_PRIMARY,
    val dnsSecondary: String = Constants.DEFAULT_DNS_SECONDARY,
    val mtu: Int = Constants.DEFAULT_MTU,
    val splitTunnelMode: SplitTunnelMode = SplitTunnelMode.DISABLED,
    val splitTunnelPackages: Set<String> = emptySet(),
    val enableSniffing: Boolean = true,
    val enableFakeDns: Boolean = false,
    val routingMode: RoutingMode = RoutingMode.BYPASS_LAN,
    val logLevel: LogLevelPreference = LogLevelPreference.WARN,
    val pingTestUrl: String = Constants.DEFAULT_PING_URL,
) {
    fun validatedMtu(): Int = mtu.coerceIn(Constants.MIN_MTU, Constants.MAX_MTU)
}
