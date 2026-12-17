package ir.amirhesambandegan.voidray.engine.api

data class CidrAddress(
    val address: String,
    val prefixLength: Int,
) {
    companion object {
        fun parse(cidr: String): CidrAddress? {
            val parts = cidr.trim().split("/")
            if (parts.size != 2) return null
            val addr = parts[0].trim()
            val prefix = parts[1].trim().toIntOrNull() ?: return null
            if (addr.isEmpty() || prefix < 0) return null
            return CidrAddress(addr, prefix)
        }
    }
}

/**
 * Engine-independent description of the Android TUN interface to establish via VpnService.Builder.
 */
data class TunConfiguration(
    val sessionName: String,
    val mtu: Int,
    val ipv4Addresses: List<CidrAddress> = emptyList(),
    val ipv6Addresses: List<CidrAddress> = emptyList(),
    val ipv4Routes: List<CidrAddress> = emptyList(),
    val ipv4ExcludeRoutes: List<CidrAddress> = emptyList(),
    val ipv6Routes: List<CidrAddress> = emptyList(),
    val ipv6ExcludeRoutes: List<CidrAddress> = emptyList(),
    val dnsServers: List<String> = emptyList(),
    val includePackages: List<String> = emptyList(),
    val excludePackages: List<String> = emptyList(),
    val httpProxyHost: String? = null,
    val httpProxyPort: Int? = null,
    val allowBypass: Boolean = false,
    val isMetered: Boolean = false,
)
