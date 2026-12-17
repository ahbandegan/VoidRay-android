package ir.amirhesambandegan.voidray.core.common

object Constants {
    // Database & Preferences
    const val DATABASE_NAME = "voidray.db"
    const val SETTINGS_DATASTORE_NAME = "voidray_settings"

    // Security / Keystore
    const val KEYSTORE_PROVIDER = "AndroidKeyStore"
    const val KEYSTORE_ALIAS = "voidray_profile_aes256_gcm_key"

    // VPN TUN defaults
    const val VPN_SESSION_NAME = "VoidRay"
    const val DEFAULT_MTU = 1500
    const val MIN_MTU = 1280
    const val MAX_MTU = 9000

    const val SINGBOX_TUN_IPV4 = "172.19.0.1/30"
    const val SINGBOX_TUN_IPV6 = "fdfe:dcba:9876::1/126"

    const val XRAY_TUN_IPV4_ADDRESS = "10.111.0.1"
    const val XRAY_TUN_IPV4_PREFIX = 30
    const val XRAY_TUN_IPV6_ADDRESS = "fd00:111::1"
    const val XRAY_TUN_IPV6_PREFIX = 126
    const val XRAY_TUN_INTERFACE_NAME = "xray0"

    const val DEFAULT_DNS_PRIMARY = "1.1.1.1"
    const val DEFAULT_DNS_SECONDARY = "8.8.8.8"
    const val DEFAULT_PING_URL = "https://www.gstatic.com/generate_204"
    const val DEFAULT_PING_TIMEOUT_MS = 5_000
    const val DEFAULT_SUBSCRIPTION_TIMEOUT_MS = 15_000
    const val DEFAULT_SUBSCRIPTION_UPDATE_INTERVAL_HOURS = 24

    // Private LAN CIDRs for LAN bypass
    val PRIVATE_IPV4_CIDRS = listOf(
        "10.0.0.0/8",
        "100.64.0.0/10",
        "127.0.0.0/8",
        "169.254.0.0/16",
        "172.16.0.0/12",
        "192.168.0.0/16",
        "224.0.0.0/4",
        "255.255.255.255/32",
    )

    val PRIVATE_IPV6_CIDRS = listOf(
        "::1/128",
        "fc00::/7",
        "fe80::/10",
        "ff00::/8",
    )

    // Notification
    const val VPN_NOTIFICATION_CHANNEL_ID = "voidray_vpn_channel"
    const val VPN_NOTIFICATION_ID = 1001

    // Log ring buffer
    const val MAX_LOG_ENTRIES = 300
    const val STATS_POLL_INTERVAL_MS = 1_000L
    const val NOTIFICATION_UPDATE_INTERVAL_MS = 2_000L
}
