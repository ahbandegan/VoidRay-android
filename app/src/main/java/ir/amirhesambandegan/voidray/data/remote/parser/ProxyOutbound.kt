package ir.amirhesambandegan.voidray.data.remote.parser

import ir.amirhesambandegan.voidray.domain.model.ProxyProtocol

enum class TransportType(val value: String) {
    TCP("tcp"),
    WS("ws"),
    GRPC("grpc"),
    HTTP_UPGRADE("httpupgrade"),
    XHTTP("xhttp"),
    H2("h2"),
    QUIC("quic"),
    KCP("kcp");

    companion object {
        fun fromString(raw: String?): TransportType {
            return when (raw?.trim()?.lowercase()) {
                "ws", "websocket" -> WS
                "grpc" -> GRPC
                "httpupgrade" -> HTTP_UPGRADE
                "xhttp", "splithttp" -> XHTTP
                "h2", "http" -> H2
                "quic" -> QUIC
                "kcp", "mkcp" -> KCP
                else -> TCP
            }
        }
    }
}

enum class SecurityType(val value: String) {
    NONE("none"),
    TLS("tls"),
    REALITY("reality");

    companion object {
        fun fromString(raw: String?): SecurityType {
            return when (raw?.trim()?.lowercase()) {
                "tls", "xtls" -> TLS
                "reality" -> REALITY
                else -> NONE
            }
        }
    }
}

/**
 * Engine-independent structured representation of a single proxy outbound parsed from a share URI.
 */
data class ProxyOutbound(
    val name: String,
    val protocol: ProxyProtocol,
    val server: String,
    val port: Int,
    // Credentials
    val uuid: String? = null,
    val password: String? = null,
    val username: String? = null,
    val encryption: String? = null, // VLESS encryption / VMess security / SS cipher method
    val alterId: Int = 0,
    val flow: String? = null,
    // Transport
    val transport: TransportType = TransportType.TCP,
    val host: String? = null,
    val path: String? = null,
    val serviceName: String? = null,
    val headerType: String? = null,
    val xhttpMode: String? = null,
    // Security (TLS / Reality)
    val security: SecurityType = SecurityType.NONE,
    val sni: String? = null,
    val fingerprint: String? = null,
    val alpn: List<String> = emptyList(),
    val allowInsecure: Boolean = false,
    val realityPublicKey: String? = null,
    val realityShortId: String? = null,
    val realitySpiderX: String? = null,
    // Hysteria2 / TUIC / WireGuard / SS plugin extras
    val obfsType: String? = null,
    val obfsPassword: String? = null,
    val congestionControl: String? = null,
    val udpRelayMode: String? = null,
    val plugin: String? = null,
    val pluginOpts: String? = null,
    val wireguardPrivateKey: String? = null,
    val wireguardPublicKey: String? = null,
    val wireguardPresharedKey: String? = null,
    val wireguardLocalAddress: List<String> = emptyList(),
    val wireguardReserved: List<Int> = emptyList(),
    val originalUri: String? = null,
)
