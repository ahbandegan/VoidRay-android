package ir.amirhesambandegan.voidray.engine.xray

import android.content.Context
import android.system.Os
import android.system.OsConstants
import ir.amirhesambandegan.voidray.core.common.AppResult
import ir.amirhesambandegan.voidray.core.common.Constants
import ir.amirhesambandegan.voidray.core.util.VoidRayLogger
import ir.amirhesambandegan.voidray.domain.model.AppSettings
import ir.amirhesambandegan.voidray.domain.model.ProxyProtocol
import ir.amirhesambandegan.voidray.domain.model.ServerProfile
import ir.amirhesambandegan.voidray.domain.model.VpnEngineType
import ir.amirhesambandegan.voidray.domain.model.VpnStatistics
import ir.amirhesambandegan.voidray.engine.api.EngineConfig
import ir.amirhesambandegan.voidray.engine.api.EngineState
import ir.amirhesambandegan.voidray.engine.api.VpnEngine
import ir.amirhesambandegan.voidray.engine.api.VpnPlatformBridge
import ir.amirhesambandegan.voidray.platform.AndroidVpnPlatform
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Production native Xray-core adapter backed by `libXray.aar` (API v3) and Xray's native Android TUN inbound.
 */
class XrayEngine(
    private val configMapper: XrayConfigMapper,
    private val bridge: XrayBridge = XrayBridge(),
) : VpnEngine {

    override val engineType: VpnEngineType = VpnEngineType.XRAY

    private val lifecycleMutex = Mutex()
    private val engineScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val _state = MutableStateFlow<EngineState>(EngineState.Idle)
    override val state: StateFlow<EngineState> = _state.asStateFlow()

    private val _statistics = MutableStateFlow(VpnStatistics())
    override val statistics: StateFlow<VpnStatistics> = _statistics.asStateFlow()

    private var activePlatform: VpnPlatformBridge? = null
    private var vpnPlatformStats: AndroidVpnPlatform? = null
    private var statsJob: Job? = null
    private var assetDirectoryPath: String = ""

    @Volatile
    private var startedAtMs: Long = 0L

    override suspend fun initialize(context: Context) = withContext(Dispatchers.IO) {
        val appCtx = context.applicationContext
        val assetDir = File(appCtx.filesDir, "xray_assets").apply { mkdirs() }
        assetDirectoryPath = assetDir.absolutePath
        copyBundledGeoAssetsIfPresent(appCtx, assetDir)
        runCatching { Os.setenv("XRAY_LOCATION_ASSET", assetDirectoryPath, true) }
        if (vpnPlatformStats == null) {
            vpnPlatformStats = AndroidVpnPlatform(appCtx)
        }
        VoidRayLogger.i(TAG, "Xray initialized (version=${getVersion()})")
    }

    override suspend fun validateConfig(
        rawConfig: String,
        settings: AppSettings,
    ): AppResult<Unit> = withContext(Dispatchers.IO) {
        val tempProfile = ServerProfile(
            name = "validate",
            protocol = ProxyProtocol.RAW_XRAY,
            serverAddress = "",
            serverPort = 0,
            engineType = VpnEngineType.XRAY,
            rawUri = if (rawConfig.trimStart().startsWith("{")) null else rawConfig,
            rawConfig = rawConfig,
        )
        val built = configMapper.buildValidationJson(tempProfile, settings, assetDirectoryPath)
        val json = built.getOrNull() ?: return@withContext AppResult.Failure(built.errorOrNull()!!)

        // libXray.testXray requires no active managed Xray instance in the same process.
        if (isRunning()) {
            AppResult.Success(Unit)
        } else {
            bridge.testXray(json)
        }
    }

    override suspend fun start(
        config: EngineConfig,
        platform: VpnPlatformBridge,
    ): AppResult<Unit> = lifecycleMutex.withLock {
        withContext(Dispatchers.IO) {
            startInternal(config, platform)
        }
    }

    override suspend fun reload(
        config: EngineConfig,
        platform: VpnPlatformBridge,
    ): AppResult<Unit> = lifecycleMutex.withLock {
        withContext(Dispatchers.IO) {
            stopInternal()
            startInternal(config, platform)
        }
    }

    override suspend fun onNetworkChanged() {
        withContext(Dispatchers.IO) {
            if (_state.value != EngineState.Running) return@withContext
            when (val res = bridge.resetConnections()) {
                is AppResult.Success -> {
                    VoidRayLogger.d(
                        TAG,
                        "Xray resetConnections: closed=${res.value.closed}, kept=${res.value.kept}, canceled=${res.value.canceled}",
                    )
                }

                is AppResult.Failure -> {
                    VoidRayLogger.w(TAG, "Xray resetConnections warning: ${res.error.message}")
                }
            }
        }
    }

    override suspend fun stop() = lifecycleMutex.withLock {
        withContext(Dispatchers.IO) {
            stopInternal()
        }
    }

    override fun isRunning(): Boolean {
        if (_state.value != EngineState.Running) return false
        return bridge.getXrayState().getOrNull() ?: false
    }

    override fun getStatistics(): VpnStatistics = _statistics.value

    override fun getVersion(): String {
        return bridge.xrayVersion().getOrNull()?.takeIf { it.isNotBlank() } ?: "libXray-v3"
    }

    override suspend fun release() {
        stop()
    }

    private fun startInternal(
        config: EngineConfig,
        platform: VpnPlatformBridge,
    ): AppResult<Unit> {
        return try {
            if (_state.value == EngineState.Running || bridge.getXrayState().getOrNull() == true) {
                stopInternal()
            }
            _state.value = EngineState.Starting
            activePlatform = platform
            if (vpnPlatformStats == null) {
                vpnPlatformStats = AndroidVpnPlatform(platform.appContext)
            }
            if (assetDirectoryPath.isBlank()) {
                val dir = File(config.assetDir).apply { mkdirs() }
                assetDirectoryPath = dir.absolutePath
            }

            // 1. Register Android socket protection & process finder BEFORE starting core
            bridge.registerSocketProtection { fd -> platform.protectSocket(fd) }
            bridge.registerProcessFinder(
                findUid = { network, srcIp, srcPort, dstIp, dstPort ->
                    val proto = when (network.lowercase()) {
                        "udp" -> OsConstants.IPPROTO_UDP
                        else -> OsConstants.IPPROTO_TCP
                    }
                    platform.findConnectionOwnerUid(proto, srcIp, srcPort, dstIp, dstPort).toLong()
                },
            )

            // 2. Establish Android TUN interface and obtain FD
            val tunConfig = configMapper.buildTunConfiguration(config)
            val tunFd = platform.openTun(tunConfig)
            require(tunFd >= 0) { "Invalid Android TUN file descriptor" }

            // 3. Pass TUN FD & asset path via BOTH process env and Xray JSON `env` block
            runCatching {
                Os.setenv("XRAY_TUN_FD", tunFd.toString(), true)
                Os.setenv("XRAY_LOCATION_ASSET", config.assetDir.ifBlank { assetDirectoryPath }, true)
            }

            val built = configMapper.buildXrayJson(config, tunFd)
            val xrayJson = built.getOrNull()
                ?: run {
                    platform.closeTun()
                    val err = built.errorOrNull()!!
                    _state.value = EngineState.Error(err.message)
                    return AppResult.Failure(err)
                }

            // 4. Configure Go default DNS resolver with protected dialer so domain dialing never loops
            val primaryDns = config.settings.dnsPrimary.ifBlank { Constants.DEFAULT_DNS_PRIMARY }
            bridge.setDns({ fd -> platform.protectSocket(fd) }, primaryDns)

            // 5. Launch Xray-core through libXray API v3
            val runResult = bridge.runXray(xrayJson)
            if (runResult is AppResult.Failure) {
                stopInternal()
                _state.value = EngineState.Error(runResult.error.message, runResult.error.cause)
                return runResult
            }

            startedAtMs = System.currentTimeMillis()
            _statistics.value = VpnStatistics()
            _state.value = EngineState.Running
            startTrafficStatsPolling()

            VoidRayLogger.i(TAG, "Xray-core ${getVersion()} started successfully")
            AppResult.Success(Unit)
        } catch (t: Throwable) {
            VoidRayLogger.e(TAG, "Failed to start Xray-core", t)
            stopInternal()
            val err = XrayErrorMapper.map("Failed to start Xray-core", t)
            _state.value = EngineState.Error(err.message, t)
            AppResult.Failure(err)
        }
    }

    private fun stopInternal() {
        _state.value = EngineState.Stopping

        statsJob?.cancel()
        statsJob = null

        // Stop Xray FIRST while TUN file descriptor is still valid
        runCatching { bridge.stopXray() }
            .onFailure { VoidRayLogger.w(TAG, "stopXray warning", it) }

        bridge.resetDns()
        runCatching { Os.unsetenv("XRAY_TUN_FD") }

        // Close TUN FD only AFTER Xray-core has completely stopped
        runCatching { activePlatform?.closeTun() }
        activePlatform = null
        startedAtMs = 0L
        _statistics.value = VpnStatistics()
        _state.value = EngineState.Idle
    }

    private fun startTrafficStatsPolling() {
        statsJob?.cancel()
        val statsProvider = vpnPlatformStats ?: return

        val baselineTx = statsProvider.getAppTxBytes()
        val baselineRx = statsProvider.getAppRxBytes()

        statsJob = engineScope.launch {
            var prevUpload = 0L
            var prevDownload = 0L

            while (isActive && _state.value == EngineState.Running) {
                delay(Constants.STATS_POLL_INTERVAL_MS)
                val currentTx = (statsProvider.getAppTxBytes() - baselineTx).coerceAtLeast(0L)
                val currentRx = (statsProvider.getAppRxBytes() - baselineRx).coerceAtLeast(0L)

                val uploadSpeed = (currentTx - prevUpload).coerceAtLeast(0L)
                val downloadSpeed = (currentRx - prevDownload).coerceAtLeast(0L)

                prevUpload = currentTx
                prevDownload = currentRx

                val duration = if (startedAtMs > 0L) {
                    (System.currentTimeMillis() - startedAtMs).coerceAtLeast(0L)
                } else {
                    0L
                }

                _statistics.value = VpnStatistics(
                    uploadBytes = currentTx,
                    downloadBytes = currentRx,
                    uploadSpeedBytesPerSec = uploadSpeed,
                    downloadSpeedBytesPerSec = downloadSpeed,
                    connectedDurationMs = duration,
                )
            }
        }
    }

    private fun copyBundledGeoAssetsIfPresent(context: Context, targetDir: File) {
        val assetNames = listOf("geoip.dat", "geosite.dat")
        for (name in assetNames) {
            val outFile = File(targetDir, name)
            if (outFile.exists() && outFile.length() > 0L) continue
            runCatching {
                context.assets.open(name).use { input ->
                    outFile.outputStream().use { output ->
                        input.copyTo(output)
                    }
                }
            }
        }
    }

    companion object {
        private const val TAG = "XrayEngine"
    }
}
