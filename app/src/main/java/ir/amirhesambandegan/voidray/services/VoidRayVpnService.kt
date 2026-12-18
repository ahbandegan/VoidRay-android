package ir.amirhesambandegan.voidray.services

import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.net.IpPrefix
import android.net.Network
import android.net.ProxyInfo
import android.net.VpnService
import android.os.Build
import android.os.ParcelFileDescriptor
import androidx.core.app.ServiceCompat
import ir.amirhesambandegan.voidray.core.common.AppResult
import ir.amirhesambandegan.voidray.core.common.Constants
import ir.amirhesambandegan.voidray.core.util.NetworkUtils
import ir.amirhesambandegan.voidray.core.util.VoidRayLogger
import ir.amirhesambandegan.voidray.domain.model.ServerProfile
import ir.amirhesambandegan.voidray.domain.model.TrafficRecord
import ir.amirhesambandegan.voidray.domain.model.VpnConnectionState
import ir.amirhesambandegan.voidray.domain.model.VpnEngineType
import ir.amirhesambandegan.voidray.domain.repository.ProfileRepository
import ir.amirhesambandegan.voidray.domain.repository.SettingsRepository
import ir.amirhesambandegan.voidray.domain.repository.TrafficHistoryRepository
import ir.amirhesambandegan.voidray.engine.api.EngineConfig
import ir.amirhesambandegan.voidray.engine.api.TunConfiguration
import ir.amirhesambandegan.voidray.engine.api.VpnEngine
import ir.amirhesambandegan.voidray.engine.api.VpnEngineFactory
import ir.amirhesambandegan.voidray.engine.api.VpnPlatformBridge
import ir.amirhesambandegan.voidray.platform.AndroidVpnPlatform
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.koin.android.ext.android.inject
import java.io.File
import java.net.InetAddress

/**
 * Android [VpnService] owning the foreground service lifecycle, TUN interface file descriptor,
 * socket protection, underlying network monitoring, and active [VpnEngine] coordination.
 */
class VoidRayVpnService : VpnService(), VpnPlatformBridge {

    companion object {
        private const val TAG = "VoidRayVpnService"

        const val ACTION_CONNECT = "ir.amirhesambandegan.voidray.CONNECT"
        const val ACTION_RECONNECT = "ir.amirhesambandegan.voidray.RECONNECT"
        const val ACTION_DISCONNECT = "ir.amirhesambandegan.voidray.DISCONNECT"

        const val EXTRA_PROFILE_ID = "vpn_profile_id"
        private const val WIDGET_STATS_UPDATE_INTERVAL_MS = 5_000L
    }

    private val profileRepository: ProfileRepository by inject()
    private val settingsRepository: SettingsRepository by inject()
    private val trafficHistoryRepository: TrafficHistoryRepository by inject()
    private val engineFactory: VpnEngineFactory by inject()
    private val stateHolder: VpnStateHolder by inject()
    private val networkUtils: NetworkUtils by inject()
    private val androidVpnPlatform: AndroidVpnPlatform by inject()

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val lifecycleMutex = Mutex()
    private val tunLock = Any()

    private lateinit var notificationManager: VpnNotificationManager

    private var activeEngine: VpnEngine? = null
    private var activeProfile: ServerProfile? = null
    private var sessionStartedAtMs: Long = 0L
    private var tunInterface: ParcelFileDescriptor? = null

    private var statsCollectorJob: Job? = null
    private var networkObserverJob: Job? = null

    override val appContext: Context
        get() = applicationContext

    override fun onCreate() {
        super.onCreate()
        notificationManager = VpnNotificationManager(this)
    }

    override fun onStartCommand(
        intent: Intent?,
        flags: Int,
        startId: Int,
    ): Int {
        when (intent?.action) {
            ACTION_CONNECT -> {
                val profileId = intent.getStringExtra(EXTRA_PROFILE_ID)
                promoteToForeground("VoidRay", "Connecting...", connected = false)
                serviceScope.launch {
                    connectInternal(profileId)
                }
            }

            ACTION_RECONNECT -> {
                val profileId = intent.getStringExtra(EXTRA_PROFILE_ID)
                promoteToForeground("VoidRay", "Reconnecting...", connected = false)
                serviceScope.launch {
                    reconnectInternal(profileId)
                }
            }

            ACTION_DISCONNECT -> {
                serviceScope.launch {
                    disconnectAndStop(finalState = VpnConnectionState.Disconnected)
                }
            }

            else -> {
                // System restarted service with null intent (e.g. Always-on VPN)
                promoteToForeground("VoidRay", "Restoring VPN...", connected = false)
                serviceScope.launch {
                    val selected = profileRepository.getSelectedProfile()
                    if (selected != null) {
                        connectInternal(selected.id)
                    } else {
                        disconnectAndStop(VpnConnectionState.Disconnected)
                    }
                }
            }
        }
        return START_NOT_STICKY
    }

    // -------------------------------------------------------------------------
    // VpnPlatformBridge implementation
    // -------------------------------------------------------------------------

    override fun openTun(config: TunConfiguration): Int {
        synchronized(tunLock) {
            // Ensure no stale FD remains before establishing a new TUN
            runCatching { tunInterface?.close() }
            tunInterface = null

            val builder = Builder()
                .setSession(config.sessionName)
                .setMtu(config.mtu)

            config.ipv4Addresses.forEach { cidr ->
                builder.addAddress(cidr.address, cidr.prefixLength)
            }
            config.ipv6Addresses.forEach { cidr ->
                builder.addAddress(cidr.address, cidr.prefixLength)
            }

            config.ipv4Routes.forEach { route ->
                builder.addRoute(route.address, route.prefixLength)
            }
            config.ipv6Routes.forEach { route ->
                builder.addRoute(route.address, route.prefixLength)
            }

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                config.ipv4ExcludeRoutes.forEach { route ->
                    runCatching {
                        val inet = InetAddress.getByName(route.address)
                        builder.excludeRoute(IpPrefix(inet, route.prefixLength))
                    }
                }
                config.ipv6ExcludeRoutes.forEach { route ->
                    runCatching {
                        val inet = InetAddress.getByName(route.address)
                        builder.excludeRoute(IpPrefix(inet, route.prefixLength))
                    }
                }
            }

            config.dnsServers.forEach { dns ->
                runCatching { builder.addDnsServer(dns) }
                    .onFailure { VoidRayLogger.w(TAG, "Skipped invalid DNS server: $dns") }
            }

            if (config.includePackages.isNotEmpty()) {
                for (pkg in config.includePackages) {
                    if (pkg == packageName) continue
                    runCatching { builder.addAllowedApplication(pkg) }
                        .onFailure { VoidRayLogger.w(TAG, "Unable to include app $pkg") }
                }
            } else {
                val excludes = (config.excludePackages + packageName).distinct()
                for (pkg in excludes) {
                    runCatching { builder.addDisallowedApplication(pkg) }
                        .onFailure { VoidRayLogger.w(TAG, "Unable to exclude app $pkg") }
                }
            }

            if (config.allowBypass) {
                builder.allowBypass()
            }

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                builder.setMetered(config.isMetered)
                if (!config.httpProxyHost.isNullOrBlank() && (config.httpProxyPort ?: 0) > 0) {
                    runCatching {
                        builder.setHttpProxy(
                            ProxyInfo.buildDirectProxy(config.httpProxyHost, config.httpProxyPort!!),
                        )
                    }
                }
            }

            val pfd = builder.establish()
                ?: throw IllegalStateException("Android VpnService.Builder.establish() returned null (VPN permission missing or revoked)")

            tunInterface = pfd
            VoidRayLogger.i(TAG, "Established Android TUN interface (mtu=${config.mtu})")
            return pfd.fd
        }
    }

    override fun closeTun() {
        synchronized(tunLock) {
            runCatching { tunInterface?.close() }
                .onFailure { VoidRayLogger.w(TAG, "Error closing TUN interface", it) }
            tunInterface = null
        }
    }

    override fun protectSocket(fd: Int): Boolean = protect(fd)

    override fun updateUnderlyingNetworks(networks: Array<Network>?): Boolean {
        return runCatching { setUnderlyingNetworks(networks) }
            .onFailure { VoidRayLogger.w(TAG, "setUnderlyingNetworks failed", it) }
            .getOrDefault(false)
    }

    override fun findConnectionOwnerUid(
        ipProtocol: Int,
        sourceAddress: String,
        sourcePort: Int,
        destinationAddress: String,
        destinationPort: Int,
    ): Int {
        return androidVpnPlatform.findConnectionOwnerUid(
            ipProtocol = ipProtocol,
            sourceAddress = sourceAddress,
            sourcePort = sourcePort,
            destinationAddress = destinationAddress,
            destinationPort = destinationPort,
        )
    }

    override fun getPackagesForUid(uid: Int): Array<String>? {
        return androidVpnPlatform.getPackagesForUid(uid)
    }

    override fun onEngineError(message: String) {
        VoidRayLogger.e(TAG, "Native engine reported error: $message")
        serviceScope.launch {
            disconnectAndStop(VpnConnectionState.Error(message))
        }
    }

    override fun onEngineStoppedUnexpectedly(reason: String?) {
        VoidRayLogger.w(TAG, "Engine stopped unexpectedly: ${reason.orEmpty()}")
        serviceScope.launch {
            val state = if (!reason.isNullOrBlank()) {
                VpnConnectionState.Error(reason)
            } else {
                VpnConnectionState.Disconnected
            }
            disconnectAndStop(state)
        }
    }

    // -------------------------------------------------------------------------
    // Internal lifecycle
    // -------------------------------------------------------------------------

    private suspend fun connectInternal(requestedProfileId: String?) = lifecycleMutex.withLock {
        val profile = if (!requestedProfileId.isNullOrBlank()) {
            profileRepository.getProfileById(requestedProfileId)
        } else {
            profileRepository.getSelectedProfile()
        }

        if (profile == null) {
            val err = VpnConnectionState.Error("No VPN profile selected")
            stateHolder.updateConnectionState(err)
            stopServiceCleanup()
            return@withLock
        }

        // Clean up any previous active session first
        teardownActiveSessionLocked()

        stateHolder.updateConnectionState(
            VpnConnectionState.Connecting(
                serverId = profile.id,
                serverName = profile.name,
            ),
        )
        notificationManager.show(
            title = "VoidRay",
            message = "Connecting to ${profile.name}...",
            connected = false,
        )

        val settings = settingsRepository.getSettings()
        val effectiveEngineType = resolveEffectiveEngine(profile)
        val engineResult = engineFactory.create(effectiveEngineType)
        val engine = when (engineResult) {
            is AppResult.Success -> engineResult.value
            is AppResult.Failure -> {
                val msg = engineResult.error.message
                VoidRayLogger.e(TAG, msg)
                stateHolder.updateConnectionState(VpnConnectionState.Error(msg, "UNSUPPORTED_ENGINE"))
                notificationManager.show("VoidRay Error", msg, connected = false)
                stopServiceCleanup()
                return@withLock
            }
        }

        val workDir = File(filesDir, "vpn_work").apply { mkdirs() }.absolutePath
        val cacheDirPath = File(cacheDir, "vpn_cache").apply { mkdirs() }.absolutePath
        val assetDirPath = File(filesDir, "xray_assets").apply { mkdirs() }.absolutePath

        val engineConfig = EngineConfig(
            profile = profile.copy(engineType = effectiveEngineType),
            settings = settings,
            workingDir = workDir,
            cacheDir = cacheDirPath,
            assetDir = assetDirPath,
            appPackageName = packageName,
        )

        try {
            engine.initialize(applicationContext)
            val startResult = engine.start(engineConfig, this@VoidRayVpnService)
            if (startResult is AppResult.Failure) {
                val msg = startResult.error.message
                VoidRayLogger.e(TAG, "Engine failed to start: $msg")
                teardownActiveSessionLocked()
                stateHolder.updateConnectionState(VpnConnectionState.Error(msg, "ENGINE_START_FAILED"))
                notificationManager.show("VoidRay Error", msg, connected = false)
                stopServiceCleanup()
                return@withLock
            }

            activeEngine = engine
            activeProfile = profile
            sessionStartedAtMs = System.currentTimeMillis()

            stateHolder.updateConnectionState(
                VpnConnectionState.Connected(
                    serverId = profile.id,
                    serverName = profile.name,
                    engineType = effectiveEngineType,
                    connectedSinceMs = sessionStartedAtMs,
                ),
            )
            notificationManager.show(
                title = "VoidRay • ${profile.name}",
                message = "Connected (${effectiveEngineType.configKey})",
                connected = true,
            )

            startObservingStatsLocked(engine, profile)
            if (settings.reconnectOnNetworkChange) {
                startObservingNetworkLocked(engine)
            }
        } catch (t: Throwable) {
            val msg = VoidRayLogger.sanitize(t.message ?: "VPN connection failed")
            VoidRayLogger.e(TAG, "Unexpected failure during connect", t)
            teardownActiveSessionLocked()
            stateHolder.updateConnectionState(VpnConnectionState.Error(msg))
            notificationManager.show("VoidRay Error", msg, connected = false)
            stopServiceCleanup()
        }
    }

    private suspend fun reconnectInternal(requestedProfileId: String?) {
        val currentProfileId = requestedProfileId
            ?: activeProfile?.id
            ?: profileRepository.getSelectedProfile()?.id

        if (currentProfileId == null) {
            disconnectAndStop(VpnConnectionState.Error("No profile available to reconnect"))
            return
        }

        val currentName = activeProfile?.name ?: "VPN"
        stateHolder.updateConnectionState(
            VpnConnectionState.Reconnecting(
                serverId = currentProfileId,
                serverName = currentName,
                reason = "Reconnecting...",
            ),
        )
        connectInternal(currentProfileId)
    }

    private suspend fun disconnectAndStop(finalState: VpnConnectionState) {
        lifecycleMutex.withLock {
            val currentName = activeProfile?.name
            if (activeEngine != null) {
                stateHolder.updateConnectionState(VpnConnectionState.Disconnecting(currentName))
            }
            teardownActiveSessionLocked()
            stateHolder.updateConnectionState(finalState)
            stopServiceCleanup()
        }
    }

    private suspend fun teardownActiveSessionLocked() {
        statsCollectorJob?.cancel()
        statsCollectorJob = null

        networkObserverJob?.cancel()
        networkObserverJob = null

        val engine = activeEngine
        val profile = activeProfile
        val startedAt = sessionStartedAtMs
        val finalStats = engine?.getStatistics() ?: stateHolder.statistics.value

        try {
            // Stop engine FIRST so it releases the TUN FD cleanly
            engine?.stop()
        } catch (t: Throwable) {
            VoidRayLogger.w(TAG, "Error stopping engine during teardown", t)
        } finally {
            activeEngine = null
            activeProfile = null
            sessionStartedAtMs = 0L
            // Now close Android TUN interface
            closeTun()
            stateHolder.resetStatistics()
        }

        // Persist traffic session summary to Room history
        if (profile != null && startedAt > 0L) {
            runCatching {
                trafficHistoryRepository.recordSession(
                    TrafficRecord(
                        profileId = profile.id,
                        profileName = profile.name,
                        engineType = engine?.engineType ?: profile.engineType,
                        startedAtMs = startedAt,
                        endedAtMs = System.currentTimeMillis(),
                        uploadBytes = finalStats.uploadBytes,
                        downloadBytes = finalStats.downloadBytes,
                    ),
                )
            }.onFailure {
                VoidRayLogger.w(TAG, "Failed to persist traffic session", it)
            }
        }
    }

    private fun startObservingStatsLocked(engine: VpnEngine, profile: ServerProfile) {
        statsCollectorJob?.cancel()
        statsCollectorJob = serviceScope.launch {
            var lastNotificationUpdate = 0L
            var lastWidgetUpdate = 0L
            engine.statistics.collectLatest { stats ->
                stateHolder.updateStatistics(stats)
                val now = System.currentTimeMillis()
                if (now - lastNotificationUpdate >= Constants.NOTIFICATION_UPDATE_INTERVAL_MS) {
                    lastNotificationUpdate = now
                    notificationManager.show(
                        title = "VoidRay • ${profile.name}",
                        message = "Connected",
                        connected = true,
                        stats = stats,
                    )
                }
                if (now - lastWidgetUpdate >= WIDGET_STATS_UPDATE_INTERVAL_MS) {
                    lastWidgetUpdate = now
                    VoidRaySystemUiSync.refreshWidget(applicationContext)
                }
            }
        }
    }

    private fun startObservingNetworkLocked(engine: VpnEngine) {
        networkObserverJob?.cancel()
        networkObserverJob = serviceScope.launch {
            var lastHandle = -1L
            networkUtils.observeUnderlyingNetwork()
                .drop(1)
                .collectLatest { netInfo ->
                    if (!netInfo.isConnected) {
                        VoidRayLogger.w(TAG, "Underlying network lost")
                        return@collectLatest
                    }
                    if (lastHandle != -1L && netInfo.networkHandle != lastHandle) {
                        VoidRayLogger.i(
                            TAG,
                            "Underlying network switched to ${netInfo.transport} (${netInfo.interfaceName}); resetting sockets",
                        )
                        engine.onNetworkChanged()
                    }
                    lastHandle = netInfo.networkHandle
                }
        }
    }

    /**
     * Share-link profiles can run on whichever engine flavor is built; raw engine JSON
     * profiles must match their declared engine.
     */
    private fun resolveEffectiveEngine(profile: ServerProfile): VpnEngineType {
        return if (!profile.rawUri.isNullOrBlank()) {
            engineFactory.activeFlavorEngine
        } else {
            profile.engineType
        }
    }

    private fun promoteToForeground(title: String, message: String, connected: Boolean) {
        val notification = notificationManager.build(title, message, connected)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            ServiceCompat.startForeground(
                this,
                VpnNotificationManager.NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE,
            )
        } else {
            startForeground(VpnNotificationManager.NOTIFICATION_ID, notification)
        }
    }

    private suspend fun stopServiceCleanup() = withContext(Dispatchers.Main) {
        notificationManager.cancel()
        ServiceCompat.stopForeground(this@VoidRayVpnService, ServiceCompat.STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onRevoke() {
        VoidRayLogger.w(TAG, "VPN permission revoked by system or another VPN app")
        serviceScope.launch {
            disconnectAndStop(VpnConnectionState.Disconnected)
        }
        super.onRevoke()
    }

    override fun onDestroy() {
        runBlocking {
            runCatching {
                lifecycleMutex.withLock {
                    teardownActiveSessionLocked()
                }
            }
        }
        if (stateHolder.connectionState.value.isActive) {
            stateHolder.updateConnectionState(VpnConnectionState.Disconnected)
        }
        serviceScope.cancel()
        super.onDestroy()
    }
}
