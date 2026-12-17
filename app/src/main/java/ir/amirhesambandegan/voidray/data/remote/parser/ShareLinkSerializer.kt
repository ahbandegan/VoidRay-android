package ir.amirhesambandegan.voidray.data.remote.parser

import ir.amirhesambandegan.voidray.core.util.FormatExtensions
import ir.amirhesambandegan.voidray.domain.model.ProxyProtocol
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import java.net.URLEncoder

/**
 * Serializes a [ProxyOutbound] back into a standard share URI for export/sharing.
 */
class ShareLinkSerializer {

    fun serialize(outbound: ProxyOutbound): String {
        if (!outbound.originalUri.isNullOrBlank()) {
            return outbound.originalUri
        }
        return when (outbound.protocol) {
            ProxyProtocol.VLESS -> serializeVless(outbound)
            ProxyProtocol.VMESS -> serializeVmess(outbound)
            ProxyProtocol.TROJAN -> serializeTrojan(outbound)
            ProxyProtocol.SHADOWSOCKS -> serializeShadowsocks(outbound)
            ProxyProtocol.HYSTERIA2 -> serializeHysteria2(outbound)
            ProxyProtocol.TUIC -> serializeTuic(outbound)
            ProxyProtocol.SOCKS -> serializeSimple("socks5", outbound)
            ProxyProtocol.HTTP -> serializeSimple("http", outbound)
            else -> outbound.originalUri.orEmpty()
        }
    }

    private fun serializeVless(o: ProxyOutbound): String {
        val params = buildQuery(
            "encryption" to (o.encryption ?: "none"),
            "security" to o.security.value,
            "type" to o.transport.value,
            "sni" to o.sni,
            "fp" to o.fingerprint,
            "flow" to o.flow,
            "host" to o.host,
            "path" to o.path,
            "serviceName" to o.serviceName,
            "pbk" to o.realityPublicKey,
            "sid" to o.realityShortId,
            "spx" to o.realitySpiderX,
            "alpn" to o.alpn.takeIf { it.isNotEmpty() }?.joinToString(","),
            "allowInsecure" to if (o.allowInsecure) "1" else null,
        )
        return "vless://${encode(o.uuid.orEmpty())}@${formatHost(o.server)}:${o.port}$params#${encode(o.name)}"
    }

    private fun serializeVmess(o: ProxyOutbound): String {
        val obj = buildJsonObject {
            put("v", "2")
            put("ps", o.name)
            put("add", o.server)
            put("port", o.port.toString())
            put("id", o.uuid.orEmpty())
            put("aid", o.alterId.toString())
            put("scy", o.encryption ?: "auto")
            put("net", o.transport.value)
            put("type", o.headerType ?: "none")
            put("host", o.host.orEmpty())
            put("path", o.path ?: o.serviceName.orEmpty())
            put("tls", if (o.security == SecurityType.TLS) "tls" else "")
            put("sni", o.sni.orEmpty())
            put("fp", o.fingerprint.orEmpty())
            put("alpn", o.alpn.joinToString(","))
        }
        return "vmess://${FormatExtensions.encodeBase64Standard(obj.toString())}"
    }

    private fun serializeTrojan(o: ProxyOutbound): String {
        val params = buildQuery(
            "security" to o.security.value,
            "type" to o.transport.value,
            "sni" to o.sni,
            "fp" to o.fingerprint,
            "host" to o.host,
            "path" to o.path,
            "serviceName" to o.serviceName,
            "alpn" to o.alpn.takeIf { it.isNotEmpty() }?.joinToString(","),
            "allowInsecure" to if (o.allowInsecure) "1" else null,
        )
        return "trojan://${encode(o.password.orEmpty())}@${formatHost(o.server)}:${o.port}$params#${encode(o.name)}"
    }

    private fun serializeShadowsocks(o: ProxyOutbound): String {
        val userInfo = FormatExtensions.encodeBase64UrlNoPadding("${o.encryption.orEmpty()}:${o.password.orEmpty()}")
        val pluginParam = if (!o.plugin.isNullOrBlank()) {
            val combined = if (o.pluginOpts.isNullOrBlank()) o.plugin else "${o.plugin};${o.pluginOpts}"
            "?plugin=${encode(combined)}"
        } else {
            ""
        }
        return "ss://$userInfo@${formatHost(o.server)}:${o.port}$pluginParam#${encode(o.name)}"
    }

    private fun serializeHysteria2(o: ProxyOutbound): String {
        val params = buildQuery(
            "sni" to o.sni,
            "insecure" to if (o.allowInsecure) "1" else null,
            "obfs" to o.obfsType,
            "obfs-password" to o.obfsPassword,
            "alpn" to o.alpn.takeIf { it.isNotEmpty() }?.joinToString(","),
        )
        return "hysteria2://${encode(o.password.orEmpty())}@${formatHost(o.server)}:${o.port}$params#${encode(o.name)}"
    }

    private fun serializeTuic(o: ProxyOutbound): String {
        val params = buildQuery(
            "sni" to o.sni,
            "congestion_control" to o.congestionControl,
            "udp_relay_mode" to o.udpRelayMode,
            "alpn" to o.alpn.takeIf { it.isNotEmpty() }?.joinToString(","),
            "allow_insecure" to if (o.allowInsecure) "1" else null,
        )
        return "tuic://${encode(o.uuid.orEmpty())}:${encode(o.password.orEmpty())}@${formatHost(o.server)}:${o.port}$params#${encode(o.name)}"
    }

    private fun serializeSimple(scheme: String, o: ProxyOutbound): String {
        val auth = if (!o.username.isNullOrBlank()) {
            "${encode(o.username)}:${encode(o.password.orEmpty())}@"
        } else {
            ""
        }
        return "$scheme://$auth${formatHost(o.server)}:${o.port}#${encode(o.name)}"
    }

    private fun buildQuery(vararg entries: Pair<String, String?>): String {
        val parts = entries
            .filter { !it.second.isNullOrBlank() }
            .map { (k, v) -> "${encode(k)}=${encode(v!!)}" }
        return if (parts.isEmpty()) "" else "?${parts.joinToString("&")}"
    }

    private fun formatHost(host: String): String {
        return if (host.contains(":") && !host.startsWith("[")) "[$host]" else host
    }

    private fun encode(value: String): String {
        return URLEncoder.encode(value, "UTF-8").replace("+", "%20")
    }
}
