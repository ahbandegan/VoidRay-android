package ir.amirhesambandegan.voidray.core.util

import android.content.Context
import android.net.ConnectivityManager
import android.net.LinkProperties
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.distinctUntilChanged

enum class NetworkTransportType {
    WIFI,
    CELLULAR,
    ETHERNET,
    OTHER,
    NONE,
}

data class ActiveNetworkInfo(
    val isConnected: Boolean = false,
    val transport: NetworkTransportType = NetworkTransportType.NONE,
    val interfaceName: String = "",
    val interfaceIndex: Int = -1,
    val isMetered: Boolean = false,
    val dnsServers: List<String> = emptyList(),
    val networkHandle: Long = 0L,
)

/**
 * Observes underlying (non-VPN) Android network connectivity changes.
 */
class NetworkUtils(
    private val context: Context,
) {

    private val connectivityManager: ConnectivityManager
        get() = context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager

    fun isNetworkAvailable(): Boolean {
        val network = connectivityManager.activeNetwork ?: return false
        val capabilities = connectivityManager.getNetworkCapabilities(network) ?: return false
        return capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    }

    fun getCurrentUnderlyingNetworkInfo(): ActiveNetworkInfo {
        val cm = connectivityManager
        val activeNetwork = cm.activeNetwork ?: return ActiveNetworkInfo()
        val caps = cm.getNetworkCapabilities(activeNetwork)
        val linkProps = cm.getLinkProperties(activeNetwork)
        return buildNetworkInfo(activeNetwork, caps, linkProps)
    }

    /**
     * Emits whenever the default physical (non-VPN) network changes (Wi-Fi <-> Cellular, disconnect, reconnect).
     */
    fun observeUnderlyingNetwork(): Flow<ActiveNetworkInfo> = callbackFlow {
        val cm = connectivityManager
        val request = NetworkRequest.Builder()
            .addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
            .addCapability(NetworkCapabilities.NET_CAPABILITY_NOT_VPN)
            .build()

        var trackedNetwork: Network? = null

        fun emitState(network: Network?) {
            if (network == null) {
                trySend(ActiveNetworkInfo())
                return
            }
            val caps = cm.getNetworkCapabilities(network)
            val props = cm.getLinkProperties(network)
            trySend(buildNetworkInfo(network, caps, props))
        }

        val callback = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) {
                trackedNetwork = network
                emitState(network)
            }

            override fun onCapabilitiesChanged(network: Network, capabilities: NetworkCapabilities) {
                if (trackedNetwork == null || trackedNetwork == network) {
                    trackedNetwork = network
                    val props = cm.getLinkProperties(network)
                    trySend(buildNetworkInfo(network, capabilities, props))
                }
            }

            override fun onLinkPropertiesChanged(network: Network, linkProperties: LinkProperties) {
                if (trackedNetwork == null || trackedNetwork == network) {
                    trackedNetwork = network
                    val caps = cm.getNetworkCapabilities(network)
                    trySend(buildNetworkInfo(network, caps, linkProperties))
                }
            }

            override fun onLost(network: Network) {
                if (trackedNetwork == network) {
                    trackedNetwork = null
                    emitState(null)
                }
            }
        }

        emitState(cm.activeNetwork)
        runCatching { cm.registerNetworkCallback(request, callback) }
            .onFailure { VoidRayLogger.w("NetworkUtils", "Failed to register network callback", it) }

        awaitClose {
            runCatching { cm.unregisterNetworkCallback(callback) }
        }
    }.distinctUntilChanged()

    private fun buildNetworkInfo(
        network: Network,
        caps: NetworkCapabilities?,
        props: LinkProperties?,
    ): ActiveNetworkInfo {
        if (caps == null) {
            return ActiveNetworkInfo()
        }
        val transport = when {
            caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> NetworkTransportType.WIFI
            caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> NetworkTransportType.CELLULAR
            caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) -> NetworkTransportType.ETHERNET
            else -> NetworkTransportType.OTHER
        }
        val ifaceName = props?.interfaceName.orEmpty()
        val ifaceIndex = if (ifaceName.isNotEmpty()) {
            runCatching { java.net.NetworkInterface.getByName(ifaceName)?.index ?: -1 }
                .getOrDefault(-1)
        } else {
            -1
        }
        val dns = props?.dnsServers?.mapNotNull { it.hostAddress }.orEmpty()
        val metered = !caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED)

        return ActiveNetworkInfo(
            isConnected = caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET),
            transport = transport,
            interfaceName = ifaceName,
            interfaceIndex = ifaceIndex,
            isMetered = metered,
            dnsServers = dns,
            networkHandle = network.networkHandle,
        )
    }
}
