package ir.amirhesambandegan.voidray.data.remote.parser

import ir.amirhesambandegan.voidray.core.common.AppError
import ir.amirhesambandegan.voidray.core.common.AppResult
import ir.amirhesambandegan.voidray.core.util.FormatExtensions
import ir.amirhesambandegan.voidray.domain.model.ProxyProtocol
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.net.URI
import java.net.URLDecoder

/**
 * Pure Kotlin share-link parser supporting VLESS, VMess, Trojan, Shadowsocks,
 * Hysteria2, TUIC, WireGuard, SOCKS5, and HTTP proxy URIs.
 */
class ShareLinkParser(
    private val json: Json = Json { ignoreUnknownKeys = true; isLenient = true },
) {

    fun isShareLink(line: String): Boolean {
        val trimmed = line.trim().lowercase()
        return SUPPORTED_SCHEMES.any { trimmed.startsWith("$it://") }
    }

    fun parse(rawLink: String): AppResult<ProxyOutbound> {
        val trimmed = rawLink.trim()
        if (trimmed.isEmpty()) {
            return AppResult.Failure(AppError.Parse("Empty proxy URI"))
        }

        val schemeIdx = trimmed.indexOf("://")
        if (schemeIdx <= 0) {
            return AppResult.Failure(AppError.Parse("Invalid proxy URI format"))
        }

        val scheme = trimmed.substring(0, schemeIdx).lowercase()
        return try {
            when (scheme) {
                "vless" -> parseVless(trimmed)
                "vmess" -> parseVmess(trimmed)
                "trojan" -> parseTrojan(trimmed)
                "ss" -> parseShadowsocks(trimmed)
                "hy2", "hysteria2" -> parseHysteria2(trimmed)
                "tuic" -> parseTuic(trimmed)
                "wg", "wireguard" -> parseWireGuard(trimmed)
                "socks", "socks5" -> parseSocksOrHttp(trimmed, ProxyProtocol.SOCKS)
                "http", "https" -> parseSocksOrHttp(trimmed, ProxyProtocol.HTTP)
                else -> AppResult.Failure(AppError.Parse("Unsupported proxy scheme: $scheme"))
            }
        } catch (t: Throwable) {
            AppResult.Failure(AppError.Parse("Failed to parse $scheme URI: ${t.message}", t))
        }
    }

    private fun parseVless(rawUri: String): AppResult<ProxyOutbound> {
        val parts = parseStandardUri(rawUri)
            ?: return AppResult.Failure(AppError.Parse("Malformed VLESS URI"))

        val uuid = urlDecode(parts.userInfo.orEmpty())
        if (uuid.isBlank()) {
            return AppResult.Failure(AppError.Parse("VLESS URI missing UUID"))
        }

        val params = parts.queryParams
        val security = SecurityType.fromString(params["security"])
        val transport = TransportType.fromString(params["type"])
        val name = parts.fragment?.takeIf { it.isNotBlank() } ?: "${parts.host}:${parts.port}"

        return AppResult.Success(
            ProxyOutbound(
                name = name,
                protocol = ProxyProtocol.VLESS,
                server = parts.host,
                port = parts.port,
                uuid = uuid,
                encryption = params["encryption"]?.takeIf { it.isNotBlank() } ?: "none",
                flow = params["flow"]?.takeIf { it.isNotBlank() },
                transport = transport,
                host = params["host"]?.takeIf { it.isNotBlank() },
                path = params["path"]?.takeIf { it.isNotBlank() },
                serviceName = (params["serviceName"] ?: params["service_name"])?.takeIf { it.isNotBlank() },
                headerType = params["headerType"]?.takeIf { it.isNotBlank() },
                xhttpMode = params["mode"]?.takeIf { it.isNotBlank() },
                security = security,
                sni = (params["sni"] ?: params["peer"])?.takeIf { it.isNotBlank() },
                fingerprint = params["fp"]?.takeIf { it.isNotBlank() },
                alpn = splitCommaList(params["alpn"]),
                allowInsecure = isTruthy(params["allowInsecure"] ?: params["insecure"]),
                realityPublicKey = params["pbk"]?.takeIf { it.isNotBlank() },
                realityShortId = params["sid"]?.takeIf { it.isNotBlank() },
                realitySpiderX = params["spx"]?.takeIf { it.isNotBlank() },
                originalUri = rawUri,
            ),
        )
    }

    private fun parseVmess(rawUri: String): AppResult<ProxyOutbound> {
        val body = rawUri.substringAfter("vmess://").trim()
        // Standard v2rayN format: vmess://<base64-json>
        val decoded = FormatExtensions.decodeBase64Tolerant(body)
        if (decoded != null && decoded.trimStart().startsWith("{")) {
            val obj = json.parseToJsonElement(decoded).jsonObject
            val server = obj.stringField("add")
                ?: return AppResult.Failure(AppError.Parse("VMess JSON missing 'add' host"))
            val port = obj.intField("port")
                ?: return AppResult.Failure(AppError.Parse("VMess JSON missing valid 'port'"))
            val uuid = obj.stringField("id")
                ?: return AppResult.Failure(AppError.Parse("VMess JSON missing 'id'"))

            val name = obj.stringField("ps")?.takeIf { it.isNotBlank() } ?: "$server:$port"
            val net = TransportType.fromString(obj.stringField("net"))
            val tlsRaw = obj.stringField("tls")
            val security = if (tlsRaw.equals("tls", ignoreCase = true) || tlsRaw == "1") {
                SecurityType.TLS
            } else {
                SecurityType.NONE
            }

            return AppResult.Success(
                ProxyOutbound(
                    name = name,
                    protocol = ProxyProtocol.VMESS,
                    server = server,
                    port = port,
                    uuid = uuid,
                    encryption = obj.stringField("scy")?.takeIf { it.isNotBlank() } ?: "auto",
                    alterId = obj.intField("aid") ?: 0,
                    transport = net,
                    host = obj.stringField("host")?.takeIf { it.isNotBlank() },
                    path = obj.stringField("path")?.takeIf { it.isNotBlank() },
                    serviceName = if (net == TransportType.GRPC) {
                        obj.stringField("path")?.takeIf { it.isNotBlank() }
                    } else {
                        null
                    },
                    headerType = obj.stringField("type")?.takeIf { it.isNotBlank() },
                    security = security,
                    sni = (obj.stringField("sni") ?: obj.stringField("host"))?.takeIf { it.isNotBlank() },
                    fingerprint = obj.stringField("fp")?.takeIf { it.isNotBlank() },
                    alpn = splitCommaList(obj.stringField("alpn")),
                    allowInsecure = isTruthy(obj.stringField("allowInsecure") ?: obj.stringField("skip-cert-verify")),
                    originalUri = rawUri,
                ),
            )
        }

        // Fallback: URI-style vmess://uuid@host:port?params#name
        val parts = parseStandardUri(rawUri)
            ?: return AppResult.Failure(AppError.Parse("Malformed VMess URI"))
        val uuid = urlDecode(parts.userInfo.orEmpty())
        if (uuid.isBlank()) {
            return AppResult.Failure(AppError.Parse("VMess URI missing UUID"))
        }
        val params = parts.queryParams
        return AppResult.Success(
            ProxyOutbound(
                name = parts.fragment?.takeIf { it.isNotBlank() } ?: "${parts.host}:${parts.port}",
                protocol = ProxyProtocol.VMESS,
                server = parts.host,
                port = parts.port,
                uuid = uuid,
                encryption = params["encryption"] ?: params["scy"] ?: "auto",
                alterId = params["aid"]?.toIntOrNull() ?: 0,
                transport = TransportType.fromString(params["type"] ?: params["net"]),
                host = params["host"],
                path = params["path"],
                serviceName = params["serviceName"],
                security = SecurityType.fromString(params["security"] ?: params["tls"]),
                sni = params["sni"],
                fingerprint = params["fp"],
                alpn = splitCommaList(params["alpn"]),
                allowInsecure = isTruthy(params["allowInsecure"] ?: params["insecure"]),
                originalUri = rawUri,
            ),
        )
    }

    private fun parseTrojan(rawUri: String): AppResult<ProxyOutbound> {
        val parts = parseStandardUri(rawUri)
            ?: return AppResult.Failure(AppError.Parse("Malformed Trojan URI"))
        val password = urlDecode(parts.userInfo.orEmpty())
        if (password.isBlank()) {
            return AppResult.Failure(AppError.Parse("Trojan URI missing password"))
        }
        val params = parts.queryParams
        // Trojan defaults to TLS unless explicitly set to none/reality
        val security = params["security"]?.let { SecurityType.fromString(it) } ?: SecurityType.TLS
        val transport = TransportType.fromString(params["type"])
        val name = parts.fragment?.takeIf { it.isNotBlank() } ?: "${parts.host}:${parts.port}"

        return AppResult.Success(
            ProxyOutbound(
                name = name,
                protocol = ProxyProtocol.TROJAN,
                server = parts.host,
                port = parts.port,
                password = password,
                transport = transport,
                host = params["host"]?.takeIf { it.isNotBlank() },
                path = params["path"]?.takeIf { it.isNotBlank() },
                serviceName = (params["serviceName"] ?: params["service_name"])?.takeIf { it.isNotBlank() },
                security = security,
                sni = (params["sni"] ?: params["peer"] ?: parts.host).takeIf { it.isNotBlank() },
                fingerprint = params["fp"]?.takeIf { it.isNotBlank() },
                alpn = splitCommaList(params["alpn"]),
                allowInsecure = isTruthy(params["allowInsecure"] ?: params["insecure"]),
                realityPublicKey = params["pbk"]?.takeIf { it.isNotBlank() },
                realityShortId = params["sid"]?.takeIf { it.isNotBlank() },
                realitySpiderX = params["spx"]?.takeIf { it.isNotBlank() },
                originalUri = rawUri,
            ),
        )
    }

    private fun parseShadowsocks(rawUri: String): AppResult<ProxyOutbound> {
        val withoutScheme = rawUri.substringAfter("ss://")
        val fragmentSplit = withoutScheme.split("#", limit = 2)
        val fragment = fragmentSplit.getOrNull(1)?.let { urlDecode(it) }
        val mainAndQuery = fragmentSplit[0].split("?", limit = 2)
        val mainPart = mainAndQuery[0].trimEnd('/')
        val queryParams = parseQuery(mainAndQuery.getOrNull(1))

        val method: String
        val password: String
        val host: String
        val port: Int

        if (mainPart.contains("@")) {
            // SIP002: base64(method:password)@host:port OR plain method:password@host:port
            val atIdx = mainPart.lastIndexOf("@")
            val userPart = mainPart.substring(0, atIdx)
            val hostPortPart = mainPart.substring(atIdx + 1)

            val decodedUser = if (userPart.contains(":")) {
                urlDecode(userPart)
            } else {
                FormatExtensions.decodeBase64Tolerant(urlDecode(userPart))
                    ?: return AppResult.Failure(AppError.Parse("Invalid Shadowsocks credentials encoding"))
            }
            val colonIdx = decodedUser.indexOf(":")
            if (colonIdx <= 0) {
                return AppResult.Failure(AppError.Parse("Shadowsocks credentials missing method:password"))
            }
            method = decodedUser.substring(0, colonIdx)
            password = decodedUser.substring(colonIdx + 1)
            val hp = splitHostPort(hostPortPart)
                ?: return AppResult.Failure(AppError.Parse("Invalid Shadowsocks host:port"))
            host = hp.first
            port = hp.second
        } else {
            // Legacy: ss://base64(method:password@host:port)
            val decoded = FormatExtensions.decodeBase64Tolerant(mainPart)
                ?: return AppResult.Failure(AppError.Parse("Invalid legacy Shadowsocks Base64 payload"))
            val atIdx = decoded.lastIndexOf("@")
            if (atIdx <= 0) {
                return AppResult.Failure(AppError.Parse("Malformed legacy Shadowsocks payload"))
            }
            val creds = decoded.substring(0, atIdx)
            val hostPortPart = decoded.substring(atIdx + 1)
            val colonIdx = creds.indexOf(":")
            if (colonIdx <= 0) {
                return AppResult.Failure(AppError.Parse("Legacy Shadowsocks missing method:password"))
            }
            method = creds.substring(0, colonIdx)
            password = creds.substring(colonIdx + 1)
            val hp = splitHostPort(hostPortPart)
                ?: return AppResult.Failure(AppError.Parse("Invalid legacy Shadowsocks host:port"))
            host = hp.first
            port = hp.second
        }

        val pluginRaw = queryParams["plugin"]
        val pluginName = pluginRaw?.substringBefore(";")?.takeIf { it.isNotBlank() }
        val pluginOpts = pluginRaw?.substringAfter(";", "")?.takeIf { it.isNotBlank() }

        return AppResult.Success(
            ProxyOutbound(
                name = fragment?.takeIf { it.isNotBlank() } ?: "$host:$port",
                protocol = ProxyProtocol.SHADOWSOCKS,
                server = host,
                port = port,
                encryption = method,
                password = password,
                plugin = pluginName,
                pluginOpts = pluginOpts,
                originalUri = rawUri,
            ),
        )
    }

    private fun parseHysteria2(rawUri: String): AppResult<ProxyOutbound> {
        val parts = parseStandardUri(rawUri)
            ?: return AppResult.Failure(AppError.Parse("Malformed Hysteria2 URI"))
        val password = urlDecode(parts.userInfo.orEmpty())
        if (password.isBlank()) {
            return AppResult.Failure(AppError.Parse("Hysteria2 URI missing auth password"))
        }
        val params = parts.queryParams
        return AppResult.Success(
            ProxyOutbound(
                name = parts.fragment?.takeIf { it.isNotBlank() } ?: "${parts.host}:${parts.port}",
                protocol = ProxyProtocol.HYSTERIA2,
                server = parts.host,
                port = parts.port,
                password = password,
                security = SecurityType.TLS,
                sni = (params["sni"] ?: parts.host).takeIf { it.isNotBlank() },
                alpn = splitCommaList(params["alpn"]),
                allowInsecure = isTruthy(params["insecure"] ?: params["allowInsecure"]),
                obfsType = params["obfs"]?.takeIf { it.isNotBlank() },
                obfsPassword = params["obfs-password"]?.takeIf { it.isNotBlank() },
                originalUri = rawUri,
            ),
        )
    }

    private fun parseTuic(rawUri: String): AppResult<ProxyOutbound> {
        val parts = parseStandardUri(rawUri)
            ?: return AppResult.Failure(AppError.Parse("Malformed TUIC URI"))
        val userInfo = urlDecode(parts.userInfo.orEmpty())
        val colonIdx = userInfo.indexOf(":")
        val uuid = if (colonIdx >= 0) userInfo.substring(0, colonIdx) else userInfo
        val password = if (colonIdx >= 0) userInfo.substring(colonIdx + 1) else ""
        if (uuid.isBlank()) {
            return AppResult.Failure(AppError.Parse("TUIC URI missing UUID"))
        }
        val params = parts.queryParams
        return AppResult.Success(
            ProxyOutbound(
                name = parts.fragment?.takeIf { it.isNotBlank() } ?: "${parts.host}:${parts.port}",
                protocol = ProxyProtocol.TUIC,
                server = parts.host,
                port = parts.port,
                uuid = uuid,
                password = password,
                security = SecurityType.TLS,
                sni = (params["sni"] ?: parts.host).takeIf { it.isNotBlank() },
                alpn = splitCommaList(params["alpn"]),
                allowInsecure = isTruthy(params["allow_insecure"] ?: params["insecure"] ?: params["allowInsecure"]),
                congestionControl = params["congestion_control"] ?: "bbr",
                udpRelayMode = params["udp_relay_mode"] ?: "native",
                originalUri = rawUri,
            ),
        )
    }

    private fun parseWireGuard(rawUri: String): AppResult<ProxyOutbound> {
        val parts = parseStandardUri(rawUri)
            ?: return AppResult.Failure(AppError.Parse("Malformed WireGuard URI"))
        val privateKey = urlDecode(parts.userInfo.orEmpty())
        val params = parts.queryParams
        val publicKey = params["publickey"] ?: params["public_key"] ?: params["peerPublicKey"]
        val presharedKey = (params["presharedkey"] ?: params["pre_shared_key"] ?: params["psk"])
            ?.takeIf { it.isNotBlank() }
        if (privateKey.isBlank() || publicKey.isNullOrBlank()) {
            return AppResult.Failure(AppError.Parse("WireGuard URI missing private/public key"))
        }
        val addresses = splitCommaList(params["address"] ?: "172.16.0.2/32")
        val reserved = splitCommaList(params["reserved"]).mapNotNull { it.toIntOrNull() }

        return AppResult.Success(
            ProxyOutbound(
                name = parts.fragment?.takeIf { it.isNotBlank() } ?: "${parts.host}:${parts.port}",
                protocol = ProxyProtocol.WIREGUARD,
                server = parts.host,
                port = parts.port,
                wireguardPrivateKey = privateKey,
                wireguardPublicKey = publicKey,
                wireguardPresharedKey = presharedKey,
                wireguardLocalAddress = addresses,
                wireguardReserved = reserved,
                originalUri = rawUri,
            ),
        )
    }

    private fun parseSocksOrHttp(rawUri: String, protocol: ProxyProtocol): AppResult<ProxyOutbound> {
        val parts = parseStandardUri(rawUri)
            ?: return AppResult.Failure(AppError.Parse("Malformed ${protocol.displayName} URI"))
        val rawAuth = parts.userInfo?.let { info ->
            if (info.contains(":")) urlDecode(info) else FormatExtensions.decodeBase64Tolerant(info) ?: urlDecode(info)
        }
        val username = rawAuth?.substringBefore(":", "")?.takeIf { it.isNotBlank() }
        val password = rawAuth?.substringAfter(":", "")?.takeIf { it.isNotBlank() }

        return AppResult.Success(
            ProxyOutbound(
                name = parts.fragment?.takeIf { it.isNotBlank() } ?: "${parts.host}:${parts.port}",
                protocol = protocol,
                server = parts.host,
                port = parts.port,
                username = username,
                password = password,
                security = if (rawUri.startsWith("https://", ignoreCase = true)) SecurityType.TLS else SecurityType.NONE,
                originalUri = rawUri,
            ),
        )
    }

    private data class ParsedUri(
        val userInfo: String?,
        val host: String,
        val port: Int,
        val queryParams: Map<String, String>,
        val fragment: String?,
    )

    private fun parseStandardUri(rawUri: String): ParsedUri? {
        // Manual parsing is more resilient than java.net.URI for unescaped characters in share links
        val withoutScheme = rawUri.substringAfter("://")
        val fragmentIdx = withoutScheme.indexOf('#')
        val beforeFragment = if (fragmentIdx >= 0) withoutScheme.substring(0, fragmentIdx) else withoutScheme
        val fragment = if (fragmentIdx >= 0) urlDecode(withoutScheme.substring(fragmentIdx + 1)) else null

        val queryIdx = beforeFragment.indexOf('?')
        val authorityAndPath = if (queryIdx >= 0) beforeFragment.substring(0, queryIdx) else beforeFragment
        val queryString = if (queryIdx >= 0) beforeFragment.substring(queryIdx + 1) else null

        val authority = authorityAndPath.substringBefore('/')
        val atIdx = authority.lastIndexOf('@')
        val userInfo = if (atIdx >= 0) authority.substring(0, atIdx) else null
        val hostPort = if (atIdx >= 0) authority.substring(atIdx + 1) else authority

        val hp = splitHostPort(hostPort) ?: return null
        return ParsedUri(
            userInfo = userInfo,
            host = hp.first,
            port = hp.second,
            queryParams = parseQuery(queryString),
            fragment = fragment,
        )
    }

    private fun splitHostPort(hostPort: String): Pair<String, Int>? {
        val trimmed = hostPort.trim()
        if (trimmed.isEmpty()) return null
        return if (trimmed.startsWith("[")) {
            val closeIdx = trimmed.indexOf(']')
            if (closeIdx <= 1) return null
            val host = trimmed.substring(1, closeIdx)
            val rest = trimmed.substring(closeIdx + 1)
            val port = if (rest.startsWith(":")) rest.substring(1).toIntOrNull() else null
            if (port == null || port !in 1..65535) return null
            host to port
        } else {
            val colonIdx = trimmed.lastIndexOf(':')
            if (colonIdx <= 0) return null
            val host = trimmed.substring(0, colonIdx)
            val port = trimmed.substring(colonIdx + 1).toIntOrNull()
            if (host.isBlank() || port == null || port !in 1..65535) return null
            host to port
        }
    }

    private fun parseQuery(query: String?): Map<String, String> {
        if (query.isNullOrBlank()) return emptyMap()
        val result = LinkedHashMap<String, String>()
        for (pair in query.split("&")) {
            if (pair.isBlank()) continue
            val eqIdx = pair.indexOf('=')
            if (eqIdx > 0) {
                val key = urlDecode(pair.substring(0, eqIdx))
                val value = urlDecode(pair.substring(eqIdx + 1))
                result[key] = value
            }
        }
        return result
    }

    private fun urlDecode(value: String): String {
        return runCatching {
            URLDecoder.decode(value.replace("+", "%2B"), "UTF-8")
        }.getOrDefault(value)
    }

    private fun splitCommaList(value: String?): List<String> {
        if (value.isNullOrBlank()) return emptyList()
        return value.split(",").map { it.trim() }.filter { it.isNotEmpty() }
    }

    private fun isTruthy(value: String?): Boolean {
        return value.equals("1", ignoreCase = true) ||
            value.equals("true", ignoreCase = true) ||
            value.equals("yes", ignoreCase = true)
    }

    private fun JsonObject.stringField(key: String): String? {
        val element = this[key] ?: return null
        return (element as? JsonPrimitive)?.contentOrNull
    }

    private fun JsonObject.intField(key: String): Int? {
        val primitive = this[key]?.jsonPrimitive ?: return null
        return primitive.intOrNull ?: primitive.contentOrNull?.trim()?.toIntOrNull()
    }

    companion object {
        private val SUPPORTED_SCHEMES = listOf(
            "vless",
            "vmess",
            "trojan",
            "ss",
            "hy2",
            "hysteria2",
            "tuic",
            "wg",
            "wireguard",
            "socks",
            "socks5",
            "http",
            "https",
        )
    }
}
