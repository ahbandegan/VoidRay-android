package ir.amirhesambandegan.voidray.engine.xray

import ir.amirhesambandegan.voidray.core.common.AppResult
import ir.amirhesambandegan.voidray.core.common.map
import ir.amirhesambandegan.voidray.core.util.VoidRayLogger
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.addJsonObject
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import libXray.DialerController
import libXray.LibXray
import libXray.ProcessFinder

data class XrayResetConnectionsStats(
    val closed: Long,
    val kept: Long,
    val canceled: Long,
)

data class XrayPingBatchItem(
    val xrayJson: String,
    val outboundTag: String = "proxy",
)

data class XrayPingBatchResult(
    val success: Boolean,
    val delayMs: Long,
    val error: String? = null,
)

/**
 * Typed Kotlin bridge over `libXray.aar` (API Version 3 structured JSON `LibXray.invoke`).
 */
class XrayBridge(
    private val json: Json = Json {
        ignoreUnknownKeys = true
        isLenient = true
    },
) {

    fun registerSocketProtection(protectSocket: (Int) -> Boolean) {
        val controller = DialerController { fd ->
            protectSocket(fd.toInt())
        }
        LibXray.registerDialerController(controller)
        LibXray.registerListenerController(controller)
    }

    fun registerProcessFinder(
        findUid: (protocol: String, srcIp: String, srcPort: Int, dstIp: String, dstPort: Int) -> Long,
        fallbackUid: Long = -1L,
    ) {
        val finder = ProcessFinder { network, srcIp, srcPort, dstIp, dstPort ->
            runCatching {
                findUid(network, srcIp, srcPort.toInt(), dstIp, dstPort.toInt())
            }.getOrDefault(fallbackUid)
        }
        LibXray.registerProcessFinder(finder, fallbackUid)
    }

    fun setDns(protectSocket: (Int) -> Boolean, dnsServer: String): AppResult<Unit> {
        return try {
            val formatted = if (dnsServer.contains(":")) dnsServer else "$dnsServer:53"
            LibXray.setDNS(DialerController { fd -> protectSocket(fd.toInt()) }, formatted)
            AppResult.Success(Unit)
        } catch (t: Throwable) {
            AppResult.Failure(XrayErrorMapper.map("Failed to configure Xray resolver DNS", t))
        }
    }

    fun resetDns() {
        runCatching { LibXray.resetDNS() }
            .onFailure { VoidRayLogger.w(TAG, "resetDNS warning", it) }
    }

    fun runXray(xrayJson: String): AppResult<Unit> {
        val payload = buildJsonObject {
            put("xrayJson", xrayJson)
        }
        return invokeRaw(METHOD_RUN_XRAY, payload).map { }
    }

    fun stopXray(): AppResult<Unit> {
        return invokeRaw(METHOD_STOP_XRAY, null).map { }
    }

    fun getXrayState(): AppResult<Boolean> {
        return invokeRaw(METHOD_GET_XRAY_STATE, null).map { data ->
            data?.get("running")?.jsonPrimitive?.booleanOrNull ?: false
        }
    }

    fun xrayVersion(): AppResult<String> {
        return invokeRaw(METHOD_XRAY_VERSION, null).map { data ->
            data?.get("version")?.jsonPrimitive?.contentOrNull.orEmpty()
        }
    }

    fun testXray(xrayJson: String): AppResult<Unit> {
        val payload = buildJsonObject {
            put("xrayJson", xrayJson)
        }
        return invokeRaw(METHOD_TEST_XRAY, payload).map { }
    }

    fun resetConnections(): AppResult<XrayResetConnectionsStats> {
        return invokeRaw(METHOD_RESET_CONNECTIONS, null).map { data ->
            XrayResetConnectionsStats(
                closed = data?.get("closed")?.jsonPrimitive?.longOrNull ?: 0L,
                kept = data?.get("kept")?.jsonPrimitive?.longOrNull ?: 0L,
                canceled = data?.get("canceled")?.jsonPrimitive?.longOrNull ?: 0L,
            )
        }
    }

    fun convertShareLinksToXrayJson(shareText: String): AppResult<String> {
        val payload = buildJsonObject {
            put("text", shareText)
        }
        return invokeRaw(METHOD_CONVERT_LINKS_TO_JSON, payload).map { data ->
            data?.toString().orEmpty()
        }
    }

    fun convertXrayJsonToShareLinks(xrayJson: String): AppResult<String> {
        val payload = buildJsonObject {
            put("xrayJson", xrayJson)
        }
        return invokeRaw(METHOD_CONVERT_JSON_TO_LINKS, payload).map { data ->
            data?.get("links")?.jsonPrimitive?.contentOrNull.orEmpty()
        }
    }

    fun decodeSubscriptionText(text: String): AppResult<String> {
        val payload = buildJsonObject {
            put("text", text)
        }
        return invokeRaw(METHOD_DECODE_SUBSCRIPTION, payload).map { data ->
            data?.get("text")?.jsonPrimitive?.contentOrNull.orEmpty()
        }
    }

    fun pingBatch(
        items: List<XrayPingBatchItem>,
        url: String,
        timeoutSeconds: Int = 5,
        warm: Boolean = false,
    ): AppResult<List<XrayPingBatchResult>> {
        val payload = buildJsonObject {
            put("timeout", timeoutSeconds.coerceIn(2, 15))
            put("url", url)
            put("warm", warm)
            putJsonArray("configs") {
                items.forEach { item ->
                    addJsonObject {
                        put("xrayJson", item.xrayJson)
                        put("outboundTag", item.outboundTag)
                    }
                }
            }
        }
        return invokeRaw(METHOD_PING_BATCH, payload).map { data ->
            val resultsArray = data?.get("results")?.jsonArray
                ?: data?.get("items")?.jsonArray
                ?: return@map emptyList()

            resultsArray.map { element ->
                val obj = element.jsonObject
                val ok = obj["success"]?.jsonPrimitive?.booleanOrNull ?: false
                val delay = obj["delay"]?.jsonPrimitive?.longOrNull ?: -1L
                val err = obj["error"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }
                XrayPingBatchResult(
                    success = ok && delay > 0L,
                    delayMs = if (ok && delay > 0L) delay else -1L,
                    error = err,
                )
            }
        }
    }

    fun getFreePorts(count: Int): AppResult<List<Int>> {
        val payload = buildJsonObject {
            put("count", count)
        }
        return invokeRaw(METHOD_GET_FREE_PORTS, payload).map { data ->
            data?.get("ports")?.jsonArray?.mapNotNull { it.jsonPrimitive.intOrNull }.orEmpty()
        }
    }

    private fun invokeRaw(method: String, payload: JsonObject?): AppResult<JsonObject?> {
        return try {
            val request = buildJsonObject {
                put("apiVersion", LibXray.LibXrayAPIVersion)
                put("method", method)
                if (payload != null) {
                    put("payload", payload)
                }
            }
            val rawResponse = LibXray.invoke(request.toString())
            if (rawResponse.isNullOrBlank()) {
                return AppResult.Failure(XrayErrorMapper.map("Empty response from libXray.$method"))
            }

            val root = json.parseToJsonElement(rawResponse).jsonObject
            val success = root["success"]?.jsonPrimitive?.booleanOrNull ?: false
            if (!success) {
                val errMsg = root["error"]?.jsonPrimitive?.contentOrNull
                    ?: "libXray.$method failed"
                return AppResult.Failure(XrayErrorMapper.map(errMsg))
            }

            val dataObj = runCatching { root["data"]?.jsonObject }.getOrNull()
            AppResult.Success(dataObj)
        } catch (t: Throwable) {
            VoidRayLogger.e(TAG, "libXray.invoke($method) threw exception", t)
            AppResult.Failure(XrayErrorMapper.map("libXray.$method exception", t))
        }
    }

    companion object {
        private const val TAG = "XrayBridge"
        private const val METHOD_RUN_XRAY = "runXray"
        private const val METHOD_STOP_XRAY = "stopXray"
        private const val METHOD_GET_XRAY_STATE = "getXrayState"
        private const val METHOD_XRAY_VERSION = "xrayVersion"
        private const val METHOD_TEST_XRAY = "testXray"
        private const val METHOD_RESET_CONNECTIONS = "resetConnections"
        private const val METHOD_CONVERT_LINKS_TO_JSON = "convertShareLinksToXrayJson"
        private const val METHOD_CONVERT_JSON_TO_LINKS = "convertXrayJsonToShareLinks"
        private const val METHOD_DECODE_SUBSCRIPTION = "decodeSubscriptionText"
        private const val METHOD_GET_FREE_PORTS = "getFreePorts"
        private const val METHOD_PING_BATCH = "pingBatch"
    }
}
