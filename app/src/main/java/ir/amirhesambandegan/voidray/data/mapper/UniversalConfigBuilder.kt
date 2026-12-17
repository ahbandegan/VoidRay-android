package ir.amirhesambandegan.voidray.data.mapper

import ir.amirhesambandegan.voidray.core.common.AppError
import ir.amirhesambandegan.voidray.core.common.AppResult
import ir.amirhesambandegan.voidray.core.common.Constants
import ir.amirhesambandegan.voidray.data.remote.parser.ProxyOutbound
import ir.amirhesambandegan.voidray.data.remote.parser.SecurityType
import ir.amirhesambandegan.voidray.data.remote.parser.ShareLinkParser
import ir.amirhesambandegan.voidray.data.remote.parser.TransportType
import ir.amirhesambandegan.voidray.domain.model.AppSettings
import ir.amirhesambandegan.voidray.domain.model.LogLevelPreference
import ir.amirhesambandegan.voidray.domain.model.ProxyProtocol
import ir.amirhesambandegan.voidray.domain.model.RoutingMode
import ir.amirhesambandegan.voidray.domain.model.ServerProfile
import ir.amirhesambandegan.voidray.domain.model.SplitTunnelMode
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.add
import kotlinx.serialization.json.addJsonObject
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject

/**
 * Pure Kotlin config generator for both sing-box (v1.14 schema) and Xray-core (v26+ native TUN schema).
 * Lives in `src/main` so both config pipelines are fully unit-testable across all product flavors.
 */
class UniversalConfigBuilder(
    private val shareLinkParser: ShareLinkParser,
    private val json: Json = Json {
        prettyPrint = true
        ignoreUnknownKeys = true
        isLenient = true
    },
) {

    /**
     * Generates a complete sing-box 1.14 JSON configuration from a [ServerProfile] and [AppSettings].
     */
    fun buildSingBoxJson(
        profile: ServerProfile,
        settings: AppSettings,
        appPackageName: String,
    ): AppResult<String> {
        val raw = profile.rawConfig.trim()
        if (raw.startsWith("{")) {
            return patchRawSingBoxJson(raw, settings, appPackageName)
        }

        val uriSource = profile.rawUri?.takeIf { it.isNotBlank() } ?: raw
        val parsed = shareLinkParser.parse(uriSource)
        val outbound = parsed.getOrNull()
            ?: return AppResult.Failure(
                parsed.errorOrNull() ?: AppError.Parse("Cannot build sing-box config from profile"),
            )

        val proxyOutboundObj = buildSingBoxOutbound(outbound)
            ?: return AppResult.Failure(
                AppError.Validation("Protocol ${outbound.protocol.displayName} is not supported by sing-box builder"),
            )

        val singBoxConfig = buildJsonObject {
            putJsonObject("log") {
                put("disabled", false)
                put("level", settings.logLevel.toSingBoxLevel())
                put("timestamp", true)
            }
            put("dns", buildSingBoxDns(settings))
            putJsonArray("inbounds") {
                add(buildSingBoxTunInbound(settings, appPackageName))
            }
            putJsonArray("outbounds") {
                add(proxyOutboundObj)
                addJsonObject {
                    put("type", "direct")
                    put("tag", "direct")
                }
            }
            put("route", buildSingBoxRoute(settings))
        }

        return AppResult.Success(json.encodeToString(JsonObject.serializer(), singBoxConfig))
    }

    /**
     * Generates a complete Xray-core JSON configuration with native Android `tun` inbound
     * and `env` block (`xray.tun.fd`, `xray.location.asset`, `libxray.conntrack`).
     */
    fun buildXrayJson(
        profile: ServerProfile,
        settings: AppSettings,
        tunFd: Int?,
        assetDir: String,
    ): AppResult<String> {
        val raw = profile.rawConfig.trim()
        if (raw.startsWith("{")) {
            return patchRawXrayJson(raw, settings, tunFd, assetDir)
        }

        val uriSource = profile.rawUri?.takeIf { it.isNotBlank() } ?: raw
        val parsed = shareLinkParser.parse(uriSource)
        val outbound = parsed.getOrNull()
            ?: return AppResult.Failure(
                parsed.errorOrNull() ?: AppError.Parse("Cannot build Xray config from profile"),
            )

        val proxyOutboundObj = buildXrayOutbound(outbound)
            ?: return AppResult.Failure(
                AppError.Validation(
                    "Protocol ${outbound.protocol.displayName} is not supported by Xray-core; use the sing-box flavor for Hysteria2/TUIC.",
                ),
            )

        val xrayConfig = buildJsonObject {
            put("env", buildXrayEnv(tunFd, assetDir))
            putJsonObject("log") {
                put("loglevel", settings.logLevel.toXrayLevel())
            }
            putJsonObject("stats") {}
            putJsonObject("policy") {
                putJsonObject("levels") {
                    putJsonObject("0") {
                        put("statsUserUplink", true)
                        put("statsUserDownlink", true)
                    }
                }
                putJsonObject("system") {
                    put("statsInboundUplink", true)
                    put("statsInboundDownlink", true)
                    put("statsOutboundUplink", true)
                    put("statsOutboundDownlink", true)
                }
            }
            put("dns", buildXrayDns(settings))
            putJsonArray("inbounds") {
                add(buildXrayTunInbound(settings))
            }
            putJsonArray("outbounds") {
                add(proxyOutboundObj)
                addJsonObject {
                    put("tag", "direct")
                    put("protocol", "freedom")
                    putJsonObject("settings") {
                        put("domainStrategy", "UseIP")
                    }
                }
                addJsonObject {
                    put("tag", "block")
                    put("protocol", "blackhole")
                    putJsonObject("settings") {
                        putJsonObject("response") {
                            put("type", "http")
                        }
                    }
                }
            }
            put("routing", buildXrayRouting(settings))
        }

        return AppResult.Success(json.encodeToString(JsonObject.serializer(), xrayConfig))
    }

    // -------------------------------------------------------------------------
    // sing-box 1.14 builders
    // -------------------------------------------------------------------------

    private fun patchRawSingBoxJson(
        rawJson: String,
        settings: AppSettings,
        appPackageName: String,
    ): AppResult<String> {
        val root = runCatching { json.parseToJsonElement(rawJson).jsonObject }
            .getOrElse { return AppResult.Failure(AppError.Parse("Invalid sing-box JSON: ${it.message}", it)) }

        val mutable = root.toMutableMap()
        val existingInbounds = (root["inbounds"] as? JsonArray).orEmpty()
        val hasTunInbound = existingInbounds.any {
            (it as? JsonObject)?.get("type")?.jsonPrimitive?.contentOrNull == "tun"
        }
        if (!hasTunInbound) {
            mutable["inbounds"] = buildJsonArray {
                add(buildSingBoxTunInbound(settings, appPackageName))
                existingInbounds.forEach { add(it) }
            }
        }

        // Ensure auto_detect_interface is enabled on Android
        val routeObj = (root["route"] as? JsonObject)?.toMutableMap() ?: mutableMapOf()
        if (!routeObj.containsKey("auto_detect_interface")) {
            routeObj["auto_detect_interface"] = JsonPrimitive(true)
        }
        mutable["route"] = JsonObject(routeObj)

        return AppResult.Success(json.encodeToString(JsonObject.serializer(), JsonObject(mutable)))
    }

    private fun buildSingBoxTunInbound(
        settings: AppSettings,
        appPackageName: String,
    ): JsonObject = buildJsonObject {
        put("type", "tun")
        put("tag", "tun-in")
        put("mtu", settings.validatedMtu())
        put("stack", "system")
        put("auto_route", true)
        put("strict_route", true)
        putJsonArray("address") {
            add(Constants.SINGBOX_TUN_IPV4)
            if (settings.ipv6Enabled) {
                add(Constants.SINGBOX_TUN_IPV6)
            }
        }
        when (settings.splitTunnelMode) {
            SplitTunnelMode.INCLUDE_APPS -> {
                val allowed = settings.splitTunnelPackages.filter { it != appPackageName }
                if (allowed.isNotEmpty()) {
                    putJsonArray("include_package") {
                        allowed.forEach { add(it) }
                    }
                }
            }

            SplitTunnelMode.EXCLUDE_APPS -> {
                putJsonArray("exclude_package") {
                    add(appPackageName)
                    settings.splitTunnelPackages.filter { it != appPackageName }.forEach { add(it) }
                }
            }

            SplitTunnelMode.DISABLED -> {
                putJsonArray("exclude_package") {
                    add(appPackageName)
                }
            }
        }
    }

    private fun buildSingBoxDns(settings: AppSettings): JsonObject = buildJsonObject {
        val primaryDns = settings.dnsPrimary.ifBlank { Constants.DEFAULT_DNS_PRIMARY }
        putJsonArray("servers") {
            addJsonObject {
                put("tag", "remote-dns")
                put("type", "udp")
                put("server", primaryDns)
                put("detour", "proxy")
            }
            addJsonObject {
                put("tag", "local-dns")
                put("type", "local")
            }
            if (settings.enableFakeDns) {
                addJsonObject {
                    put("tag", "fakeip-dns")
                    put("type", "fakeip")
                    put("inet4_range", "198.18.0.0/15")
                    if (settings.ipv6Enabled) {
                        put("inet6_range", "fc00::/18")
                    }
                }
            }
        }
        putJsonArray("rules") {
            if (settings.enableFakeDns) {
                addJsonObject {
                    putJsonArray("query_type") {
                        add("A")
                        if (settings.ipv6Enabled) add("AAAA")
                    }
                    put("server", "fakeip-dns")
                }
            }
        }
        put("final", "remote-dns")
        put("strategy", if (settings.ipv6Enabled) "prefer_ipv4" else "ipv4_only")
        put("independent_cache", true)
    }

    private fun buildSingBoxRoute(settings: AppSettings): JsonObject = buildJsonObject {
        put("default_domain_resolver", "local-dns")
        put("auto_detect_interface", true)
        put("final", "proxy")
        putJsonArray("rules") {
            if (settings.enableSniffing) {
                addJsonObject {
                    put("action", "sniff")
                }
            }
            addJsonObject {
                put("protocol", "dns")
                put("action", "hijack-dns")
            }
            if (settings.bypassLan || settings.routingMode != RoutingMode.GLOBAL) {
                addJsonObject {
                    put("ip_is_private", true)
                    put("outbound", "direct")
                }
            }
            if (settings.routingMode == RoutingMode.BYPASS_LAN_AND_LOCAL_DOMAINS) {
                addJsonObject {
                    putJsonArray("domain_suffix") {
                        add(".local")
                        add(".lan")
                        add(".home.arpa")
                    }
                    put("outbound", "direct")
                }
            }
        }
    }

    private fun buildSingBoxOutbound(o: ProxyOutbound): JsonObject? {
        return when (o.protocol) {
            ProxyProtocol.VLESS -> buildJsonObject {
                put("type", "vless")
                put("tag", "proxy")
                put("server", o.server)
                put("server_port", o.port)
                put("uuid", o.uuid.orEmpty())
                if (!o.flow.isNullOrBlank()) put("flow", o.flow)
                buildSingBoxTls(o)?.let { put("tls", it) }
                buildSingBoxTransport(o)?.let { put("transport", it) }
            }

            ProxyProtocol.VMESS -> buildJsonObject {
                put("type", "vmess")
                put("tag", "proxy")
                put("server", o.server)
                put("server_port", o.port)
                put("uuid", o.uuid.orEmpty())
                put("security", o.encryption ?: "auto")
                put("alter_id", o.alterId)
                buildSingBoxTls(o)?.let { put("tls", it) }
                buildSingBoxTransport(o)?.let { put("transport", it) }
            }

            ProxyProtocol.TROJAN -> buildJsonObject {
                put("type", "trojan")
                put("tag", "proxy")
                put("server", o.server)
                put("server_port", o.port)
                put("password", o.password.orEmpty())
                buildSingBoxTls(o)?.let { put("tls", it) }
                buildSingBoxTransport(o)?.let { put("transport", it) }
            }

            ProxyProtocol.SHADOWSOCKS -> buildJsonObject {
                put("type", "shadowsocks")
                put("tag", "proxy")
                put("server", o.server)
                put("server_port", o.port)
                put("method", o.encryption.orEmpty())
                put("password", o.password.orEmpty())
                if (!o.plugin.isNullOrBlank()) put("plugin", o.plugin)
                if (!o.pluginOpts.isNullOrBlank()) put("plugin_opts", o.pluginOpts)
            }

            ProxyProtocol.HYSTERIA2 -> buildJsonObject {
                put("type", "hysteria2")
                put("tag", "proxy")
                put("server", o.server)
                put("server_port", o.port)
                put("password", o.password.orEmpty())
                if (!o.obfsType.isNullOrBlank()) {
                    putJsonObject("obfs") {
                        put("type", o.obfsType)
                        if (!o.obfsPassword.isNullOrBlank()) put("password", o.obfsPassword)
                    }
                }
                putJsonObject("tls") {
                    put("enabled", true)
                    put("server_name", o.sni ?: o.server)
                    if (o.allowInsecure) put("insecure", true)
                    if (o.alpn.isNotEmpty()) {
                        putJsonArray("alpn") { o.alpn.forEach { add(it) } }
                    }
                }
            }

            ProxyProtocol.TUIC -> buildJsonObject {
                put("type", "tuic")
                put("tag", "proxy")
                put("server", o.server)
                put("server_port", o.port)
                put("uuid", o.uuid.orEmpty())
                put("password", o.password.orEmpty())
                put("congestion_control", o.congestionControl ?: "bbr")
                put("udp_relay_mode", o.udpRelayMode ?: "native")
                putJsonObject("tls") {
                    put("enabled", true)
                    put("server_name", o.sni ?: o.server)
                    if (o.allowInsecure) put("insecure", true)
                    if (o.alpn.isNotEmpty()) {
                        putJsonArray("alpn") { o.alpn.forEach { add(it) } }
                    }
                }
            }

            ProxyProtocol.SOCKS -> buildJsonObject {
                put("type", "socks")
                put("tag", "proxy")
                put("server", o.server)
                put("server_port", o.port)
                put("version", "5")
                if (!o.username.isNullOrBlank()) put("username", o.username)
                if (!o.password.isNullOrBlank()) put("password", o.password)
            }

            ProxyProtocol.HTTP -> buildJsonObject {
                put("type", "http")
                put("tag", "proxy")
                put("server", o.server)
                put("server_port", o.port)
                if (!o.username.isNullOrBlank()) put("username", o.username)
                if (!o.password.isNullOrBlank()) put("password", o.password)
                buildSingBoxTls(o)?.let { put("tls", it) }
            }

            ProxyProtocol.WIREGUARD -> buildJsonObject {
                put("type", "wireguard")
                put("tag", "proxy")
                put("server", o.server)
                put("server_port", o.port)
                put("private_key", o.wireguardPrivateKey.orEmpty())
                put("peer_public_key", o.wireguardPublicKey.orEmpty())
                putJsonArray("local_address") {
                    val addrs = o.wireguardLocalAddress.ifEmpty { listOf("172.16.0.2/32") }
                    addrs.forEach { add(it) }
                }
                if (o.wireguardReserved.isNotEmpty()) {
                    putJsonArray("reserved") { o.wireguardReserved.forEach { add(it) } }
                }
            }

            else -> null
        }
    }

    private fun buildSingBoxTls(o: ProxyOutbound): JsonObject? {
        if (o.security == SecurityType.NONE) return null
        return buildJsonObject {
            put("enabled", true)
            put("server_name", o.sni ?: o.host ?: o.server)
            if (o.allowInsecure) put("insecure", true)
            if (o.alpn.isNotEmpty()) {
                putJsonArray("alpn") { o.alpn.forEach { add(it) } }
            }
            val fp = o.fingerprint?.takeIf { it.isNotBlank() }
                ?: if (o.security == SecurityType.REALITY) "chrome" else null
            if (fp != null) {
                putJsonObject("utls") {
                    put("enabled", true)
                    put("fingerprint", fp)
                }
            }
            if (o.security == SecurityType.REALITY) {
                putJsonObject("reality") {
                    put("enabled", true)
                    put("public_key", o.realityPublicKey.orEmpty())
                    if (!o.realityShortId.isNullOrBlank()) {
                        put("short_id", o.realityShortId)
                    }
                }
            }
        }
    }

    private fun buildSingBoxTransport(o: ProxyOutbound): JsonObject? {
        return when (o.transport) {
            TransportType.WS -> buildJsonObject {
                put("type", "ws")
                put("path", o.path ?: "/")
                if (!o.host.isNullOrBlank()) {
                    putJsonObject("headers") {
                        put("Host", o.host)
                    }
                }
            }

            TransportType.GRPC -> buildJsonObject {
                put("type", "grpc")
                put("service_name", o.serviceName ?: o.path?.trimStart('/').orEmpty())
            }

            TransportType.HTTP_UPGRADE -> buildJsonObject {
                put("type", "httpupgrade")
                put("path", o.path ?: "/")
                if (!o.host.isNullOrBlank()) put("host", o.host)
            }

            TransportType.H2 -> buildJsonObject {
                put("type", "http")
                put("path", o.path ?: "/")
                if (!o.host.isNullOrBlank()) {
                    putJsonArray("host") { add(o.host) }
                }
            }

            TransportType.QUIC -> buildJsonObject {
                put("type", "quic")
            }

            else -> null
        }
    }

    // -------------------------------------------------------------------------
    // Xray-core builders (with native Android TUN inbound + env.xray.tun.fd)
    // -------------------------------------------------------------------------

    private fun patchRawXrayJson(
        rawJson: String,
        settings: AppSettings,
        tunFd: Int?,
        assetDir: String,
    ): AppResult<String> {
        val root = runCatching { json.parseToJsonElement(rawJson).jsonObject }
            .getOrElse { return AppResult.Failure(AppError.Parse("Invalid Xray JSON: ${it.message}", it)) }

        val mutable = root.toMutableMap()

        // Merge env flags without overwriting user-provided custom keys
        val existingEnv = (root["env"] as? JsonObject)?.toMutableMap() ?: mutableMapOf()
        if (tunFd != null && tunFd >= 0) {
            existingEnv["xray.tun.fd"] = JsonPrimitive(tunFd.toString())
        }
        if (assetDir.isNotBlank()) {
            existingEnv["xray.location.asset"] = JsonPrimitive(assetDir)
        }
        existingEnv["libxray.conntrack"] = JsonPrimitive("true")
        mutable["env"] = JsonObject(existingEnv)

        // Ensure native TUN inbound exists for Android VpnService packet path
        val existingInbounds = (root["inbounds"] as? JsonArray).orEmpty()
        val hasTunInbound = existingInbounds.any {
            (it as? JsonObject)?.get("protocol")?.jsonPrimitive?.contentOrNull == "tun"
        }
        if (!hasTunInbound) {
            mutable["inbounds"] = buildJsonArray {
                add(buildXrayTunInbound(settings))
                existingInbounds.forEach { add(it) }
            }
        }

        if (!mutable.containsKey("stats")) {
            mutable["stats"] = buildJsonObject {}
        }

        return AppResult.Success(json.encodeToString(JsonObject.serializer(), JsonObject(mutable)))
    }

    private fun buildXrayEnv(tunFd: Int?, assetDir: String): JsonObject = buildJsonObject {
        if (tunFd != null && tunFd >= 0) {
            put("xray.tun.fd", tunFd.toString())
        }
        if (assetDir.isNotBlank()) {
            put("xray.location.asset", assetDir)
        }
        put("libxray.conntrack", "true")
    }

    private fun buildXrayTunInbound(settings: AppSettings): JsonObject = buildJsonObject {
        put("tag", "tun-in")
        put("port", 0)
        put("protocol", "tun")
        putJsonObject("settings") {
            put("name", Constants.XRAY_TUN_INTERFACE_NAME)
            put("mtu", settings.validatedMtu())
            put("userLevel", 0)
        }
        putJsonObject("sniffing") {
            put("enabled", settings.enableSniffing)
            putJsonArray("destOverride") {
                add("http")
                add("tls")
                add("quic")
                if (settings.enableFakeDns) add("fakedns")
            }
            put("routeOnly", false)
        }
    }

    private fun buildXrayDns(settings: AppSettings): JsonObject = buildJsonObject {
        val primary = settings.dnsPrimary.ifBlank { Constants.DEFAULT_DNS_PRIMARY }
        val secondary = settings.dnsSecondary.ifBlank { Constants.DEFAULT_DNS_SECONDARY }
        putJsonArray("servers") {
            add(primary)
            if (secondary != primary) add(secondary)
            add("localhost")
        }
        put("queryStrategy", if (settings.ipv6Enabled) "UseIP" else "UseIPv4")
    }

    private fun buildXrayRouting(settings: AppSettings): JsonObject = buildJsonObject {
        put("domainStrategy", "IPIfNonMatch")
        putJsonArray("rules") {
            if (settings.bypassLan || settings.routingMode != RoutingMode.GLOBAL) {
                addJsonObject {
                    put("type", "field")
                    putJsonArray("ip") {
                        Constants.PRIVATE_IPV4_CIDRS.forEach { add(it) }
                        if (settings.ipv6Enabled) {
                            Constants.PRIVATE_IPV6_CIDRS.forEach { add(it) }
                        }
                    }
                    put("outboundTag", "direct")
                }
            }
            if (settings.routingMode == RoutingMode.BYPASS_LAN_AND_LOCAL_DOMAINS) {
                addJsonObject {
                    put("type", "field")
                    putJsonArray("domain") {
                        add("domain:local")
                        add("domain:lan")
                    }
                    put("outboundTag", "direct")
                }
            }
            addJsonObject {
                put("type", "field")
                put("network", "tcp,udp")
                put("outboundTag", "proxy")
            }
        }
    }

    private fun buildXrayOutbound(o: ProxyOutbound): JsonObject? {
        return when (o.protocol) {
            ProxyProtocol.VLESS -> buildJsonObject {
                put("tag", "proxy")
                put("protocol", "vless")
                putJsonObject("settings") {
                    putJsonArray("vnext") {
                        addJsonObject {
                            put("address", o.server)
                            put("port", o.port)
                            putJsonArray("users") {
                                addJsonObject {
                                    put("id", o.uuid.orEmpty())
                                    put("encryption", o.encryption ?: "none")
                                    if (!o.flow.isNullOrBlank()) put("flow", o.flow)
                                }
                            }
                        }
                    }
                }
                put("streamSettings", buildXrayStreamSettings(o))
            }

            ProxyProtocol.VMESS -> buildJsonObject {
                put("tag", "proxy")
                put("protocol", "vmess")
                putJsonObject("settings") {
                    putJsonArray("vnext") {
                        addJsonObject {
                            put("address", o.server)
                            put("port", o.port)
                            putJsonArray("users") {
                                addJsonObject {
                                    put("id", o.uuid.orEmpty())
                                    put("alterId", o.alterId)
                                    put("security", o.encryption ?: "auto")
                                }
                            }
                        }
                    }
                }
                put("streamSettings", buildXrayStreamSettings(o))
            }

            ProxyProtocol.TROJAN -> buildJsonObject {
                put("tag", "proxy")
                put("protocol", "trojan")
                putJsonObject("settings") {
                    putJsonArray("servers") {
                        addJsonObject {
                            put("address", o.server)
                            put("port", o.port)
                            put("password", o.password.orEmpty())
                        }
                    }
                }
                put("streamSettings", buildXrayStreamSettings(o))
            }

            ProxyProtocol.SHADOWSOCKS -> buildJsonObject {
                put("tag", "proxy")
                put("protocol", "shadowsocks")
                putJsonObject("settings") {
                    putJsonArray("servers") {
                        addJsonObject {
                            put("address", o.server)
                            put("port", o.port)
                            put("method", o.encryption.orEmpty())
                            put("password", o.password.orEmpty())
                        }
                    }
                }
            }

            ProxyProtocol.SOCKS -> buildJsonObject {
                put("tag", "proxy")
                put("protocol", "socks")
                putJsonObject("settings") {
                    putJsonArray("servers") {
                        addJsonObject {
                            put("address", o.server)
                            put("port", o.port)
                            if (!o.username.isNullOrBlank()) {
                                putJsonArray("users") {
                                    addJsonObject {
                                        put("user", o.username)
                                        put("pass", o.password.orEmpty())
                                    }
                                }
                            }
                        }
                    }
                }
            }

            ProxyProtocol.HTTP -> buildJsonObject {
                put("tag", "proxy")
                put("protocol", "http")
                putJsonObject("settings") {
                    putJsonArray("servers") {
                        addJsonObject {
                            put("address", o.server)
                            put("port", o.port)
                            if (!o.username.isNullOrBlank()) {
                                putJsonArray("users") {
                                    addJsonObject {
                                        put("user", o.username)
                                        put("pass", o.password.orEmpty())
                                    }
                                }
                            }
                        }
                    }
                }
            }

            ProxyProtocol.WIREGUARD -> buildJsonObject {
                put("tag", "proxy")
                put("protocol", "wireguard")
                putJsonObject("settings") {
                    put("secretKey", o.wireguardPrivateKey.orEmpty())
                    putJsonArray("address") {
                        val addrs = o.wireguardLocalAddress.ifEmpty { listOf("172.16.0.2/32") }
                        addrs.forEach { add(it) }
                    }
                    putJsonArray("peers") {
                        addJsonObject {
                            put("publicKey", o.wireguardPublicKey.orEmpty())
                            put("endpoint", "${o.server}:${o.port}")
                        }
                    }
                    if (o.wireguardReserved.isNotEmpty()) {
                        putJsonArray("reserved") { o.wireguardReserved.forEach { add(it) } }
                    }
                }
            }

            else -> null
        }
    }

    private fun buildXrayStreamSettings(o: ProxyOutbound): JsonObject = buildJsonObject {
        val networkName = when (o.transport) {
            TransportType.TCP -> "raw"
            TransportType.WS -> "ws"
            TransportType.GRPC -> "grpc"
            TransportType.HTTP_UPGRADE -> "httpupgrade"
            TransportType.XHTTP -> "xhttp"
            TransportType.H2 -> "xhttp"
            TransportType.QUIC -> "quic"
            TransportType.KCP -> "kcp"
        }
        put("network", networkName)
        put("security", o.security.value)

        when (o.security) {
            SecurityType.TLS -> {
                putJsonObject("tlsSettings") {
                    put("serverName", o.sni ?: o.host ?: o.server)
                    put("allowInsecure", o.allowInsecure)
                    if (!o.fingerprint.isNullOrBlank()) put("fingerprint", o.fingerprint)
                    if (o.alpn.isNotEmpty()) {
                        putJsonArray("alpn") { o.alpn.forEach { add(it) } }
                    }
                }
            }

            SecurityType.REALITY -> {
                putJsonObject("realitySettings") {
                    put("serverName", o.sni ?: o.server)
                    put("fingerprint", o.fingerprint ?: "chrome")
                    put("publicKey", o.realityPublicKey.orEmpty())
                    put("shortId", o.realityShortId.orEmpty())
                    if (!o.realitySpiderX.isNullOrBlank()) put("spiderX", o.realitySpiderX)
                }
            }

            SecurityType.NONE -> Unit
        }

        when (o.transport) {
            TransportType.WS -> {
                putJsonObject("wsSettings") {
                    put("path", o.path ?: "/")
                    if (!o.host.isNullOrBlank()) {
                        put("host", o.host)
                        putJsonObject("headers") {
                            put("Host", o.host)
                        }
                    }
                }
            }

            TransportType.GRPC -> {
                putJsonObject("grpcSettings") {
                    put("serviceName", o.serviceName ?: o.path?.trimStart('/').orEmpty())
                }
            }

            TransportType.HTTP_UPGRADE -> {
                putJsonObject("httpupgradeSettings") {
                    put("path", o.path ?: "/")
                    if (!o.host.isNullOrBlank()) put("host", o.host)
                }
            }

            TransportType.XHTTP, TransportType.H2 -> {
                putJsonObject("xhttpSettings") {
                    put("path", o.path ?: "/")
                    if (!o.host.isNullOrBlank()) put("host", o.host)
                    put("mode", o.xhttpMode ?: "auto")
                }
            }

            else -> Unit
        }
    }

    private fun LogLevelPreference.toSingBoxLevel(): String = when (this) {
        LogLevelPreference.ERROR -> "error"
        LogLevelPreference.WARN -> "warn"
        LogLevelPreference.INFO -> "info"
        LogLevelPreference.DEBUG -> "debug"
    }

    private fun LogLevelPreference.toXrayLevel(): String = when (this) {
        LogLevelPreference.ERROR -> "error"
        LogLevelPreference.WARN -> "warning"
        LogLevelPreference.INFO -> "info"
        LogLevelPreference.DEBUG -> "debug"
    }
}
