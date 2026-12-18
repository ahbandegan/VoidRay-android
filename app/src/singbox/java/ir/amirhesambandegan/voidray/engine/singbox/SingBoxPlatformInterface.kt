package ir.amirhesambandegan.voidray.engine.singbox

import android.content.Context
import android.net.ConnectivityManager
import android.net.DnsResolver
import android.net.LinkProperties
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.os.Build
import android.os.CancellationSignal
import android.os.Process
import android.system.ErrnoException
import io.nekohasekai.libbox.BridgeOptions
import io.nekohasekai.libbox.BridgeSession
import io.nekohasekai.libbox.ConnectionOwner
import io.nekohasekai.libbox.ExchangeContext
import io.nekohasekai.libbox.InterfaceUpdateListener
import io.nekohasekai.libbox.Libbox
import io.nekohasekai.libbox.LocalDNSTransport
import io.nekohasekai.libbox.NeighborUpdateListener
import io.nekohasekai.libbox.NetworkInterface
import io.nekohasekai.libbox.NetworkInterfaceIterator
import io.nekohasekai.libbox.Notification
import io.nekohasekai.libbox.PlatformInterface
import io.nekohasekai.libbox.PlatformUser
import io.nekohasekai.libbox.RoutePrefixIterator
import io.nekohasekai.libbox.ShellSession
import io.nekohasekai.libbox.StringIterator
import io.nekohasekai.libbox.TunOptions
import io.nekohasekai.libbox.WIFIState
import ir.amirhesambandegan.voidray.core.common.Constants
import ir.amirhesambandegan.voidray.core.util.VoidRayLogger
import ir.amirhesambandegan.voidray.domain.model.AppSettings
import ir.amirhesambandegan.voidray.engine.api.CidrAddress
import ir.amirhesambandegan.voidray.engine.api.TunConfiguration
import ir.amirhesambandegan.voidray.engine.api.VpnPlatformBridge
import java.net.Inet6Address
import java.net.InetAddress
import java.net.InterfaceAddress
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Complete Android [PlatformInterface] implementation for libbox 1.14.0.
 * Handles TUN creation, socket protection, default physical interface monitoring,
 * interface enumeration, connection owner lookup (API 29+), and native Android DnsResolver transport.
 */
class SingBoxPlatformInterface(
    private val platform: VpnPlatformBridge,
    private val settings: AppSettings,
    private val appPackageName: String,
) : PlatformInterface {

    private val connectivityManager: ConnectivityManager
        get() = platform.appContext.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager

    private val monitorLock = Any()
    private var defaultNetworkCallback: ConnectivityManager.NetworkCallback? = null

    @Volatile
    private var activePhysicalNetwork: Network? = null

    @Volatile
    private var myInterfaceName: String = ""

    private val dnsExecutor = Executors.newCachedThreadPool()

    override fun usePlatformAutoDetectInterfaceControl(): Boolean = true

    override fun autoDetectInterfaceControl(fd: Int) {
        val protected = platform.protectSocket(fd)
        if (!protected) {
            VoidRayLogger.w(TAG, "VpnService.protect($fd) returned false")
        }
    }

    override fun openTun(options: TunOptions): Int {
        val inet4Addrs = options.inet4Address.toCidrList()
        val inet6Addrs = options.inet6Address.toCidrList()

        val ipv4Routes = mutableListOf<CidrAddress>()
        val ipv4Exclude = mutableListOf<CidrAddress>()
        val ipv6Routes = mutableListOf<CidrAddress>()
        val ipv6Exclude = mutableListOf<CidrAddress>()

        if (options.autoRoute) {
            val v4Route = options.inet4RouteAddress.toCidrList()
            val v4Range = options.inet4RouteRange.toCidrList()
            val v4Excl = options.inet4RouteExcludeAddress.toCidrList()
            ipv4Exclude.addAll(v4Excl)
            when {
                v4Route.isNotEmpty() -> ipv4Routes.addAll(v4Route)
                v4Range.isNotEmpty() -> ipv4Routes.addAll(v4Range)
                else -> ipv4Routes.add(CidrAddress("0.0.0.0", 0))
            }

            if (settings.ipv6Enabled) {
                val v6Route = options.inet6RouteAddress.toCidrList()
                val v6Range = options.inet6RouteRange.toCidrList()
                val v6Excl = options.inet6RouteExcludeAddress.toCidrList()
                ipv6Exclude.addAll(v6Excl)
                when {
                    v6Route.isNotEmpty() -> ipv6Routes.addAll(v6Route)
                    v6Range.isNotEmpty() -> ipv6Routes.addAll(v6Range)
                    inet6Addrs.isNotEmpty() -> ipv6Routes.add(CidrAddress("::", 0))
                }
            }
        }

        val dnsServers = mutableListOf<String>()
        runCatching {
            val dnsIter = options.dnsServerAddress
            if (dnsIter != null) {
                while (dnsIter.hasNext()) {
                    val server = dnsIter.next()
                    if (!server.isNullOrBlank()) dnsServers.add(server)
                }
            }
        }
        if (dnsServers.isEmpty()) {
            dnsServers.add(settings.dnsPrimary.ifBlank { Constants.DEFAULT_DNS_PRIMARY })
        }

        val includePackages = options.includePackage.toStringList()
        val excludePackages = options.excludePackage.toStringList().toMutableList()
        if (includePackages.isEmpty() && !excludePackages.contains(appPackageName)) {
            excludePackages.add(appPackageName)
        }

        val effectiveIpv6Addresses = if (settings.ipv6Enabled) {
            inet6Addrs
        } else if (settings.ipv6BlockLeak) {
            // Capture IPv6 traffic into TUN so IPv6 does not leak outside VPN when disabled
            listOf(CidrAddress(Constants.XRAY_TUN_IPV6_ADDRESS, Constants.XRAY_TUN_IPV6_PREFIX))
        } else {
            emptyList()
        }

        val effectiveIpv6Routes = if (settings.ipv6Enabled) {
            ipv6Routes
        } else if (settings.ipv6BlockLeak) {
            listOf(CidrAddress("::", 0))
        } else {
            emptyList()
        }

        val tunConfig = TunConfiguration(
            sessionName = Constants.VPN_SESSION_NAME,
            mtu = options.mtu.takeIf { it in Constants.MIN_MTU..Constants.MAX_MTU }
                ?: settings.validatedMtu(),
            ipv4Addresses = inet4Addrs.ifEmpty {
                listOf(CidrAddress.parse(Constants.SINGBOX_TUN_IPV4)!!)
            },
            ipv6Addresses = effectiveIpv6Addresses,
            ipv4Routes = ipv4Routes,
            ipv4ExcludeRoutes = ipv4Exclude,
            ipv6Routes = effectiveIpv6Routes,
            ipv6ExcludeRoutes = ipv6Exclude,
            dnsServers = dnsServers,
            includePackages = includePackages,
            excludePackages = excludePackages,
            httpProxyHost = if (options.isHTTPProxyEnabled) options.httpProxyServer else null,
            httpProxyPort = if (options.isHTTPProxyEnabled) options.httpProxyServerPort else null,
            allowBypass = false,
            isMetered = false,
        )

        return platform.openTun(tunConfig)
    }

    override fun startDefaultInterfaceMonitor(listener: InterfaceUpdateListener) {
        synchronized(monitorLock) {
            unregisterCallbackLocked()
            val cm = connectivityManager
            val request = NetworkRequest.Builder()
                .addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
                .addCapability(NetworkCapabilities.NET_CAPABILITY_NOT_VPN)
                .build()

            val callback = object : ConnectivityManager.NetworkCallback() {
                override fun onAvailable(network: Network) {
                    activePhysicalNetwork = network
                    platform.updateUnderlyingNetworks(arrayOf(network))
                    notifyListener(network, cm.getLinkProperties(network), cm.getNetworkCapabilities(network), listener)
                }

                override fun onLinkPropertiesChanged(network: Network, linkProperties: LinkProperties) {
                    if (activePhysicalNetwork == null || activePhysicalNetwork == network) {
                        activePhysicalNetwork = network
                        notifyListener(network, linkProperties, cm.getNetworkCapabilities(network), listener)
                    }
                }

                override fun onCapabilitiesChanged(network: Network, networkCapabilities: NetworkCapabilities) {
                    if (activePhysicalNetwork == null || activePhysicalNetwork == network) {
                        activePhysicalNetwork = network
                        notifyListener(network, cm.getLinkProperties(network), networkCapabilities, listener)
                    }
                }

                override fun onLost(network: Network) {
                    if (activePhysicalNetwork == network) {
                        activePhysicalNetwork = null
                        platform.updateUnderlyingNetworks(null)
                        listener.updateDefaultInterface("", -1, false, false)
                    }
                }
            }

            defaultNetworkCallback = callback
            val current = cm.activeNetwork
            if (current != null) {
                val caps = cm.getNetworkCapabilities(current)
                if (caps != null && caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_VPN)) {
                    activePhysicalNetwork = current
                    notifyListener(current, cm.getLinkProperties(current), caps, listener)
                }
            }
            cm.registerNetworkCallback(request, callback)
        }
    }

    override fun closeDefaultInterfaceMonitor(listener: InterfaceUpdateListener) {
        synchronized(monitorLock) {
            unregisterCallbackLocked()
            activePhysicalNetwork = null
        }
    }

    override fun getInterfaces(): NetworkInterfaceIterator {
        val cm = connectivityManager
        val result = mutableListOf<NetworkInterface>()

        @Suppress("DEPRECATION")
        val networks = runCatching { cm.allNetworks }.getOrDefault(emptyArray())
        for (network in networks) {
            val caps = cm.getNetworkCapabilities(network) ?: continue
            if (!caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_VPN)) continue
            val linkProps = cm.getLinkProperties(network) ?: continue
            val ifaceName = linkProps.interfaceName ?: continue
            val javaIface = runCatching { java.net.NetworkInterface.getByName(ifaceName) }.getOrNull()

            val boxIface = NetworkInterface().apply {
                name = ifaceName
                index = javaIface?.index ?: 0
                mtu = javaIface?.mtu?.takeIf { it > 0 } ?: 1500
                flags = buildInterfaceFlags(javaIface)
                type = when {
                    caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> Libbox.InterfaceTypeWIFI
                    caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> Libbox.InterfaceTypeCellular
                    caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) -> Libbox.InterfaceTypeEthernet
                    else -> Libbox.InterfaceTypeOther
                }
                metered = !caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED)

                val addrStrings = linkProps.linkAddresses.mapNotNull { la ->
                    val host = la.address?.hostAddress?.substringBefore('%') ?: return@mapNotNull null
                    "$host/${la.prefixLength}"
                }
                addresses = ListStringIterator(addrStrings)

                val dnsStrings = linkProps.dnsServers.mapNotNull { it.hostAddress?.substringBefore('%') }
                dnsServer = ListStringIterator(dnsStrings)
            }
            result.add(boxIface)
        }

        return ListNetworkInterfaceIterator(result)
    }

    override fun underNetworkExtension(): Boolean = false

    override fun includeAllNetworks(): Boolean = false

    override fun clearDNSCache() {
        VoidRayLogger.d(TAG, "DNS cache cleared")
    }

    override fun readWIFIState(): WIFIState? = null

    override fun useProcFS(): Boolean = Build.VERSION.SDK_INT < Build.VERSION_CODES.Q

    override fun findConnectionOwner(
        ipProtocol: Int,
        sourceAddress: String,
        sourcePort: Int,
        destinationAddress: String,
        destinationPort: Int,
    ): ConnectionOwner {
        val owner = ConnectionOwner()
        val uid = platform.findConnectionOwnerUid(
            ipProtocol = ipProtocol,
            sourceAddress = sourceAddress,
            sourcePort = sourcePort,
            destinationAddress = destinationAddress,
            destinationPort = destinationPort,
        )
        if (uid >= 0) {
            owner.userId = uid
            val packages = platform.getPackagesForUid(uid)?.toList().orEmpty()
            if (packages.isNotEmpty()) {
                owner.setAndroidPackageNames(ListStringIterator(packages))
                owner.userName = packages.first()
            }
        }
        return owner
    }

    override fun localDNSTransport(): LocalDNSTransport? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
            return null
        }
        return AndroidLocalDnsTransport()
    }

    override fun sendNotification(notification: Notification) {
        VoidRayLogger.i(TAG, "Core notice: ${notification.title} - ${notification.body}")
    }

    override fun cancelNotification(identifier: String, typeID: Int) = Unit

    override fun registerMyInterface(name: String) {
        myInterfaceName = name
    }

    override fun startNeighborMonitor(listener: NeighborUpdateListener) = Unit

    override fun closeNeighborMonitor(listener: NeighborUpdateListener) = Unit

    override fun usePlatformBridge(): Boolean = false

    override fun createBridge(options: BridgeOptions): BridgeSession {
        throw UnsupportedOperationException("Platform bridge is not enabled on Android")
    }

    override fun usePlatformShell(): Boolean = false

    override fun checkPlatformShell() {
        throw UnsupportedOperationException("Platform shell is not supported on Android")
    }

    override fun lookupSFTPServer(): String {
        throw UnsupportedOperationException("SFTP server is not supported on Android")
    }

    override fun lookupUser(username: String): PlatformUser {
        throw UnsupportedOperationException("Platform user lookup is not supported on Android")
    }

    override fun openShellSession(
        user: PlatformUser,
        command: String,
        environ: StringIterator,
        term: String,
        rows: Int,
        cols: Int,
    ): ShellSession {
        throw UnsupportedOperationException("Shell session is not supported on Android")
    }

    override fun readSystemSSHHostKey(): String {
        throw UnsupportedOperationException("SSH host key is not supported on Android")
    }

    override fun tailscaleHostname(): String = ""

    fun shutdown() {
        synchronized(monitorLock) {
            unregisterCallbackLocked()
        }
        dnsExecutor.shutdownNow()
    }

    private fun unregisterCallbackLocked() {
        val cb = defaultNetworkCallback ?: return
        runCatching { connectivityManager.unregisterNetworkCallback(cb) }
        defaultNetworkCallback = null
    }

    private fun notifyListener(
        network: Network,
        props: LinkProperties?,
        caps: NetworkCapabilities?,
        listener: InterfaceUpdateListener,
    ) {
        val ifaceName = props?.interfaceName.orEmpty()
        if (ifaceName.isEmpty()) return
        val ifaceIndex = runCatching {
            java.net.NetworkInterface.getByName(ifaceName)?.index ?: -1
        }.getOrDefault(-1)
        val isExpensive = caps?.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED) == false
        val isConstrained = false
        listener.updateDefaultInterface(ifaceName, ifaceIndex, isExpensive, isConstrained)
    }

    private fun buildInterfaceFlags(iface: java.net.NetworkInterface?): Int {
        if (iface == null) return 0
        var flags = 0
        runCatching {
            if (iface.isUp) flags = flags or 1
            if (iface.supportsMulticast()) flags = flags or 16
            if (iface.isLoopback) flags = flags or 4
            if (iface.isPointToPoint) flags = flags or 8
        }
        return flags
    }

    private fun RoutePrefixIterator?.toCidrList(): List<CidrAddress> {
        if (this == null) return emptyList()
        val list = mutableListOf<CidrAddress>()
        while (hasNext()) {
            val rp = next() ?: continue
            val addr = rp.address()
            val prefix = rp.prefix()
            if (!addr.isNullOrBlank() && prefix >= 0) {
                list.add(CidrAddress(addr, prefix))
            }
        }
        return list
    }

    private fun StringIterator?.toStringList(): List<String> {
        if (this == null) return emptyList()
        val list = mutableListOf<String>()
        while (hasNext()) {
            val item = next()
            if (!item.isNullOrBlank()) list.add(item)
        }
        return list
    }

    private fun findPhysicalNetwork(): Network? {
        activePhysicalNetwork?.let { return it }
        val cm = connectivityManager
        val active = cm.activeNetwork
        if (active != null) {
            val caps = cm.getNetworkCapabilities(active)
            if (caps != null && caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_VPN)) {
                return active
            }
        }
        @Suppress("DEPRECATION")
        val all = runCatching { cm.allNetworks }.getOrDefault(emptyArray())
        return all.firstOrNull { net ->
            val caps = cm.getNetworkCapabilities(net)
            caps != null &&
                caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
                caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_VPN)
        }
    }

    private inner class AndroidLocalDnsTransport : LocalDNSTransport {
        // Use lookup() instead of rawQuery() because rawQuery fails or returns empty
        // on cellular networks / Private DNS setups on many Android 14+ devices.
        override fun raw(): Boolean = false

        override fun exchange(ctx: ExchangeContext, message: ByteArray) {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
                ctx.errorCode(2)
                return
            }
            val network = findPhysicalNetwork()
            val signal = CancellationSignal()
            val latch = CountDownLatch(1)
            val completed = AtomicBoolean(false)

            ctx.onCancel {
                signal.cancel()
                latch.countDown()
            }

            DnsResolver.getInstance().rawQuery(
                network,
                message,
                DnsResolver.FLAG_EMPTY,
                dnsExecutor,
                signal,
                object : DnsResolver.Callback<ByteArray> {
                    override fun onAnswer(answer: ByteArray, rcode: Int) {
                        if (completed.compareAndSet(false, true)) {
                            ctx.rawSuccess(answer)
                            latch.countDown()
                        }
                    }

                    override fun onError(error: DnsResolver.DnsException) {
                        if (completed.compareAndSet(false, true)) {
                            val cause = error.cause
                            if (cause is ErrnoException) {
                                ctx.errnoCode(cause.errno)
                            } else {
                                ctx.errorCode(error.code)
                            }
                            latch.countDown()
                        }
                    }
                },
            )

            if (!latch.await(DNS_TIMEOUT_SECONDS, TimeUnit.SECONDS)) {
                signal.cancel()
                if (completed.compareAndSet(false, true)) {
                    ctx.errorCode(2)
                }
            }
        }

        override fun lookup(ctx: ExchangeContext, network: String, domain: String) {
            val underlying = findPhysicalNetwork()

            fun formatAddresses(addrs: List<InetAddress>): String {
                return addrs
                    .filter { addr ->
                        when (network) {
                            "ip4" -> addr !is Inet6Address
                            "ip6" -> addr is Inet6Address
                            else -> true
                        }
                    }
                    .mapNotNull { it.hostAddress?.substringBefore('%') }
                    .distinct()
                    .joinToString("\n")
            }

            fun resolveSyncFallback(): String? {
                return runCatching {
                    val list = if (underlying != null) {
                        underlying.getAllByName(domain).toList()
                    } else {
                        InetAddress.getAllByName(domain).toList()
                    }
                    formatAddresses(list)
                }.getOrNull()?.takeIf { it.isNotBlank() }
            }

            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
                val fallback = resolveSyncFallback()
                if (fallback != null) ctx.success(fallback) else ctx.errorCode(2)
                return
            }

            val signal = CancellationSignal()
            val latch = CountDownLatch(1)
            val completed = AtomicBoolean(false)

            ctx.onCancel {
                signal.cancel()
                latch.countDown()
            }

            val callback = object : DnsResolver.Callback<List<InetAddress>> {
                override fun onAnswer(answer: List<InetAddress>, rcode: Int) {
                    if (!completed.compareAndSet(false, true)) return
                    val result = formatAddresses(answer).ifBlank { resolveSyncFallback().orEmpty() }
                    ctx.success(result)
                    latch.countDown()
                }

                override fun onError(error: DnsResolver.DnsException) {
                    if (!completed.compareAndSet(false, true)) return
                    val fallback = resolveSyncFallback()
                    if (fallback != null) {
                        ctx.success(fallback)
                    } else {
                        val cause = error.cause
                        if (cause is ErrnoException) {
                            ctx.errnoCode(cause.errno)
                        } else {
                            ctx.errorCode(error.code)
                        }
                    }
                    latch.countDown()
                }
            }

            when (network) {
                "ip4" -> DnsResolver.getInstance().query(
                    underlying,
                    domain,
                    DnsResolver.TYPE_A,
                    DnsResolver.FLAG_EMPTY,
                    dnsExecutor,
                    signal,
                    callback,
                )

                "ip6" -> DnsResolver.getInstance().query(
                    underlying,
                    domain,
                    DnsResolver.TYPE_AAAA,
                    DnsResolver.FLAG_EMPTY,
                    dnsExecutor,
                    signal,
                    callback,
                )

                else -> DnsResolver.getInstance().query(
                    underlying,
                    domain,
                    DnsResolver.FLAG_EMPTY,
                    dnsExecutor,
                    signal,
                    callback,
                )
            }

            // libbox LocalDNSTransport.lookup is synchronous: block until callback completes
            // before returning so ExchangeContext holds the resolved IP addresses.
            if (!latch.await(DNS_TIMEOUT_SECONDS, TimeUnit.SECONDS)) {
                signal.cancel()
                if (completed.compareAndSet(false, true)) {
                    val fallback = resolveSyncFallback()
                    if (fallback != null) ctx.success(fallback) else ctx.errorCode(2)
                }
            }
        }
    }

    private class ListStringIterator(private val items: List<String>) : StringIterator {
        private var index = 0
        override fun hasNext(): Boolean = index < items.size
        override fun len(): Int = items.size
        override fun next(): String = items[index++]
    }

    private class ListNetworkInterfaceIterator(
        private val items: List<NetworkInterface>,
    ) : NetworkInterfaceIterator {
        private var index = 0
        override fun hasNext(): Boolean = index < items.size
        override fun next(): NetworkInterface = items[index++]
    }

    companion object {
        private const val TAG = "SingBoxPlatform"
        private const val DNS_TIMEOUT_SECONDS = 5L
    }
}
