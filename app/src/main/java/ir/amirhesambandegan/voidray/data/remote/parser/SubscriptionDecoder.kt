package ir.amirhesambandegan.voidray.data.remote.parser

import ir.amirhesambandegan.voidray.core.common.AppError
import ir.amirhesambandegan.voidray.core.common.AppResult
import ir.amirhesambandegan.voidray.core.util.FormatExtensions
import ir.amirhesambandegan.voidray.domain.model.ProxyProtocol
import ir.amirhesambandegan.voidray.domain.model.ServerProfile
import ir.amirhesambandegan.voidray.domain.model.VpnEngineType
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

data class DecodedProfilesBatch(
    val profiles: List<ServerProfile>,
    val skippedCount: Int,
    val warnings: List<String>,
)

/**
 * Detects and decodes raw pasted text, subscription payloads (Base64 or plain),
 * multi-line share links, and raw sing-box or Xray JSON configurations.
 */
class SubscriptionDecoder(
    private val shareLinkParser: ShareLinkParser,
    private val json: Json = Json { ignoreUnknownKeys = true; isLenient = true },
) {

    fun decode(
        rawText: String,
        targetEngine: VpnEngineType,
        subscriptionId: String? = null,
        fallbackName: String? = null,
    ): AppResult<DecodedProfilesBatch> {
        val trimmed = rawText.trim()
        if (trimmed.isEmpty()) {
            return AppResult.Failure(AppError.Validation("Import content is empty"))
        }

        // 1. Direct JSON config (sing-box or Xray)
        if (trimmed.startsWith("{")) {
            return decodeRawJsonConfig(trimmed, targetEngine, subscriptionId, fallbackName)
        }

        // 2. Plain multi-line share links OR Base64-encoded subscription content
        val effectiveText = if (containsShareLink(trimmed)) {
            trimmed
        } else {
            val decoded = FormatExtensions.decodeBase64Tolerant(trimmed)
            if (decoded != null && (containsShareLink(decoded) || decoded.trimStart().startsWith("{"))) {
                if (decoded.trimStart().startsWith("{")) {
                    return decodeRawJsonConfig(decoded.trim(), targetEngine, subscriptionId, fallbackName)
                }
                decoded
            } else {
                trimmed
            }
        }

        val lines = effectiveText
            .lineSequence()
            .map { it.trim() }
            .filter { it.isNotEmpty() && !it.startsWith("#") && !it.startsWith("//") }
            .toList()

        if (lines.isEmpty()) {
            return AppResult.Failure(AppError.Parse("No valid proxy links or JSON configuration found"))
        }

        val profiles = mutableListOf<ServerProfile>()
        val warnings = mutableListOf<String>()
        var skipped = 0

        for ((index, line) in lines.withIndex()) {
            if (!shareLinkParser.isShareLink(line)) {
                skipped++
                continue
            }
            when (val parsed = shareLinkParser.parse(line)) {
                is AppResult.Success -> {
                    val outbound = parsed.value
                    profiles.add(
                        ServerProfile(
                            name = outbound.name.ifBlank { fallbackName ?: "Server ${index + 1}" },
                            protocol = outbound.protocol,
                            serverAddress = outbound.server,
                            serverPort = outbound.port,
                            engineType = targetEngine,
                            rawUri = line,
                            rawConfig = line, // Normalized on demand by active engine's ConfigMapper
                            subscriptionId = subscriptionId,
                        ),
                    )
                }

                is AppResult.Failure -> {
                    skipped++
                    warnings.add("Line ${index + 1}: ${parsed.error.message}")
                }
            }
        }

        if (profiles.isEmpty()) {
            val detail = warnings.firstOrNull() ?: "Unrecognized proxy configuration format"
            return AppResult.Failure(AppError.Parse(detail))
        }

        return AppResult.Success(
            DecodedProfilesBatch(
                profiles = profiles,
                skippedCount = skipped,
                warnings = warnings,
            ),
        )
    }

    private fun decodeRawJsonConfig(
        jsonText: String,
        defaultEngine: VpnEngineType,
        subscriptionId: String?,
        fallbackName: String?,
    ): AppResult<DecodedProfilesBatch> {
        val root = runCatching { json.parseToJsonElement(jsonText).jsonObject }
            .getOrElse {
                return AppResult.Failure(AppError.Parse("Invalid JSON configuration: ${it.message}", it))
            }

        val detectedEngine = detectJsonEngineType(root) ?: defaultEngine
        if (detectedEngine == VpnEngineType.SING_BOX) {
            val splitProfiles = splitMultiOutboundSingBoxJson(root, subscriptionId)
            if (splitProfiles.size > 1) {
                return AppResult.Success(
                    DecodedProfilesBatch(
                        profiles = splitProfiles,
                        skippedCount = 0,
                        warnings = emptyList(),
                    ),
                )
            }
        }

        val protocol = when (detectedEngine) {
            VpnEngineType.SING_BOX -> ProxyProtocol.RAW_SINGBOX
            VpnEngineType.XRAY -> ProxyProtocol.RAW_XRAY
        }

        val (host, port) = extractPrimaryServerHostPort(root)
        val name = fallbackName?.takeIf { it.isNotBlank() }
            ?: root["remarks"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }
            ?: if (host.isNotBlank() && port > 0) "$host:$port" else "${protocol.displayName} Profile"

        val profile = ServerProfile(
            name = name,
            protocol = protocol,
            serverAddress = host,
            serverPort = port,
            engineType = detectedEngine,
            rawUri = null,
            rawConfig = jsonText,
            subscriptionId = subscriptionId,
        )

        return AppResult.Success(
            DecodedProfilesBatch(
                profiles = listOf(profile),
                skippedCount = 0,
                warnings = emptyList(),
            ),
        )
    }

    private fun splitMultiOutboundSingBoxJson(
        root: JsonObject,
        subscriptionId: String?,
    ): List<ServerProfile> {
        val outbounds = root["outbounds"] as? JsonArray ?: return emptyList()
        val nonProxyTypes = setOf("direct", "block", "freedom", "blackhole", "dns", "selector", "urltest")
        val proxyOutbounds = outbounds.mapNotNull { it as? JsonObject }.filter { obj ->
            val type = obj["type"]?.jsonPrimitive?.contentOrNull?.lowercase()
            !type.isNullOrBlank() && type !in nonProxyTypes && !obj["server"]?.jsonPrimitive?.contentOrNull.isNullOrBlank()
        }
        if (proxyOutbounds.size <= 1) return emptyList()

        val baseUtilityOutbounds = outbounds.mapNotNull { it as? JsonObject }.filter { obj ->
            val type = obj["type"]?.jsonPrimitive?.contentOrNull?.lowercase()
            type in setOf("direct", "block", "dns")
        }

        return proxyOutbounds.mapIndexed { index, outbound ->
            val type = outbound["type"]?.jsonPrimitive?.contentOrNull?.lowercase().orEmpty()
            val tag = outbound["tag"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
            val server = outbound["server"]?.jsonPrimitive?.contentOrNull.orEmpty()
            val port = outbound["server_port"]?.jsonPrimitive?.intOrNull ?: 0

            val normalizedOutbound = JsonObject(
                outbound.toMutableMap().apply {
                    put("tag", kotlinx.serialization.json.JsonPrimitive("proxy"))
                },
            )
            val perNodeOutbounds = JsonArray(listOf(normalizedOutbound) + baseUtilityOutbounds)
            val perNodeRoot = JsonObject(
                root.toMutableMap().apply {
                    put("outbounds", perNodeOutbounds)
                    val route = root["route"] as? JsonObject
                    if (route != null) {
                        put(
                            "route",
                            JsonObject(
                                route.toMutableMap().apply {
                                    put("final", kotlinx.serialization.json.JsonPrimitive("proxy"))
                                },
                            ),
                        )
                    }
                },
            )

            ServerProfile(
                name = tag.ifBlank { "$server:$port".ifBlank { "Server ${index + 1}" } },
                protocol = mapSingBoxOutboundProtocol(type),
                serverAddress = server,
                serverPort = port,
                engineType = VpnEngineType.SING_BOX,
                rawUri = null,
                rawConfig = json.encodeToString(JsonObject.serializer(), perNodeRoot),
                subscriptionId = subscriptionId,
            )
        }
    }

    private fun mapSingBoxOutboundProtocol(type: String): ProxyProtocol = when (type) {
        "vless" -> ProxyProtocol.VLESS
        "vmess" -> ProxyProtocol.VMESS
        "trojan" -> ProxyProtocol.TROJAN
        "shadowsocks" -> ProxyProtocol.SHADOWSOCKS
        "hysteria2" -> ProxyProtocol.HYSTERIA2
        "tuic" -> ProxyProtocol.TUIC
        "wireguard" -> ProxyProtocol.WIREGUARD
        "socks" -> ProxyProtocol.SOCKS
        "http" -> ProxyProtocol.HTTP
        else -> ProxyProtocol.RAW_SINGBOX
    }

    fun detectJsonEngineType(root: JsonObject): VpnEngineType? {
        // sing-box uses "route" & outbounds with "type"
        if (root.containsKey("route") || root.containsKey("experimental")) {
            return VpnEngineType.SING_BOX
        }
        // Xray uses "routing" & outbounds with "protocol"
        if (root.containsKey("routing") || root.containsKey("policy")) {
            return VpnEngineType.XRAY
        }
        val outbounds = root["outbounds"] as? JsonArray
        val firstOutbound = outbounds?.firstOrNull() as? JsonObject
        if (firstOutbound != null) {
            if (firstOutbound.containsKey("type")) return VpnEngineType.SING_BOX
            if (firstOutbound.containsKey("protocol")) return VpnEngineType.XRAY
        }
        return null
    }

    private fun extractPrimaryServerHostPort(root: JsonObject): Pair<String, Int> {
        val outbounds = root["outbounds"] as? JsonArray ?: return "" to 0
        for (item in outbounds) {
            val obj = item as? JsonObject ?: continue
            val type = (obj["type"] ?: obj["protocol"])?.jsonPrimitive?.contentOrNull?.lowercase()
            if (type in setOf("direct", "block", "freedom", "blackhole", "dns", "selector", "urltest")) {
                continue
            }
            // sing-box style: server + server_port
            val sbServer = obj["server"]?.jsonPrimitive?.contentOrNull
            val sbPort = obj["server_port"]?.jsonPrimitive?.intOrNull
            if (!sbServer.isNullOrBlank()) {
                return sbServer to (sbPort ?: 0)
            }
            // Xray style: settings.vnext[0] or settings.servers[0]
            val settings = obj["settings"] as? JsonObject ?: continue
            val vnext = (settings["vnext"] as? JsonArray)?.firstOrNull() as? JsonObject
            if (vnext != null) {
                val addr = vnext["address"]?.jsonPrimitive?.contentOrNull.orEmpty()
                val port = vnext["port"]?.jsonPrimitive?.intOrNull ?: 0
                if (addr.isNotBlank()) return addr to port
            }
            val server = (settings["servers"] as? JsonArray)?.firstOrNull() as? JsonObject
            if (server != null) {
                val addr = server["address"]?.jsonPrimitive?.contentOrNull.orEmpty()
                val port = server["port"]?.jsonPrimitive?.intOrNull ?: 0
                if (addr.isNotBlank()) return addr to port
            }
        }
        return "" to 0
    }

    private fun containsShareLink(text: String): Boolean {
        return text.lineSequence().any { shareLinkParser.isShareLink(it) }
    }
}
