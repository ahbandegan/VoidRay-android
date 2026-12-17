package ir.amirhesambandegan.voidray.domain.model

enum class ProxyProtocol(val displayName: String) {
    VLESS("VLESS"),
    VMESS("VMess"),
    TROJAN("Trojan"),
    SHADOWSOCKS("Shadowsocks"),
    HYSTERIA2("Hysteria2"),
    TUIC("TUIC"),
    WIREGUARD("WireGuard"),
    SOCKS("SOCKS5"),
    HTTP("HTTP"),
    RAW_SINGBOX("sing-box JSON"),
    RAW_XRAY("Xray JSON"),
    UNKNOWN("Unknown");
}
