package ir.amirhesambandegan.voidray.engine.singbox

import android.content.Context
import io.nekohasekai.libbox.CommandClient
import io.nekohasekai.libbox.CommandClientHandler
import io.nekohasekai.libbox.CommandClientOptions
import io.nekohasekai.libbox.CommandServer
import io.nekohasekai.libbox.CommandServerHandler
import io.nekohasekai.libbox.ConnectionEvents
import io.nekohasekai.libbox.Libbox
import io.nekohasekai.libbox.LogIterator
import io.nekohasekai.libbox.OutboundGroupItemIterator
import io.nekohasekai.libbox.OutboundGroupIterator
import io.nekohasekai.libbox.OverrideOptions
import io.nekohasekai.libbox.SetupOptions
import io.nekohasekai.libbox.StatusMessage
import io.nekohasekai.libbox.StringIterator
import io.nekohasekai.libbox.SystemProxyStatus
import ir.amirhesambandegan.voidray.BuildConfig
import ir.amirhesambandegan.voidray.core.common.AppResult
import ir.amirhesambandegan.voidray.core.common.Constants
import ir.amirhesambandegan.voidray.core.common.map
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
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Production native sing-box adapter backed by libbox 1.14.0 (`io.nekohasekai.libbox`).
 */
class SingBoxEngine(
    private val configMapper: SingBoxConfigMapper,
) : VpnEngine {

    override val engineType: VpnEngineType = VpnEngineType.SING_BOX

    private val lifecycleMutex = Mutex()
    private val engineScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val _state = MutableStateFlow<EngineState>(EngineState.Idle)
    override val state: StateFlow<EngineState> = _state.asStateFlow()

    private val _statistics = MutableStateFlow(VpnStatistics())
    override val statistics: StateFlow<VpnStatistics> = _statistics.asStateFlow()

    private var commandServer: CommandServer? = null
    private var statusClient: CommandClient? = null
    private var platformInterface: SingBoxPlatformInterface? = null
    private var activePlatformBridge: VpnPlatformBridge? = null
    private var activeConfig: EngineConfig? = null
    private var statusConnectJob: Job? = null

    @Volatile
    private var startedAtMs: Long = 0L

    override suspend fun initialize(context: Context) = withContext(Dispatchers.IO) {
        ensureLibboxSetup(context)
    }

    override suspend fun validateConfig(
        rawConfig: String,
        settings: AppSettings,
    ): AppResult<Unit> = withContext(Dispatchers.IO) {
        val tempProfile = ServerProfile(
            name = "validate",
            protocol = ProxyProtocol.RAW_SINGBOX,
            serverAddress = "",
            serverPort = 0,
            engineType = VpnEngineType.SING_BOX,
            rawUri = if (rawConfig.trimStart().startsWith("{")) null else rawConfig,
            rawConfig = rawConfig,
        )
        configMapper.buildAndValidate(
            profile = tempProfile,
            settings = settings,
            appPackageName = BuildConfig.APPLICATION_ID,
        ).map { Unit }
    }

    override suspend fun start(
        config: EngineConfig,
        platform: VpnPlatformBridge,
    ): AppResult<Unit> = lifecycleMutex.withLock {
        withContext(Dispatchers.IO) {
            startInternal(config, platform)
        }
    }

    private fun startInternal(
        config: EngineConfig,
        platform: VpnPlatformBridge,
    ): AppResult<Unit> {
        return try {
            if (_state.value == EngineState.Running) {
                stopInternal()
            }
            _state.value = EngineState.Starting
            ensureLibboxSetup(platform.appContext)

            val mapped = configMapper.mapToSingBoxJson(config)
            val configJson = mapped.getOrNull()
                ?: return AppResult.Failure(mapped.errorOrNull()!!).also {
                    _state.value = EngineState.Error(it.error.message)
                }

            val checkResult = configMapper.validateWithCore(configJson)
            if (checkResult is AppResult.Failure) {
                _state.value = EngineState.Error(checkResult.error.message)
                return checkResult
            }

            val sbPlatform = SingBoxPlatformInterface(
                platform = platform,
                settings = config.settings,
                appPackageName = config.appPackageName,
            )
            val serverHandler = createCommandServerHandler(platform)

            val server = Libbox.newCommandServer(serverHandler, sbPlatform)
            server.start()

            val overrideOptions = OverrideOptions().apply {
                autoRedirect = false
            }
            server.startOrReloadService(configJson, overrideOptions)

            commandServer = server
            platformInterface = sbPlatform
            activePlatformBridge = platform
            activeConfig = config
            startedAtMs = System.currentTimeMillis()
            _statistics.value = VpnStatistics()
            _state.value = EngineState.Running

            startStatusClient()
            VoidRayLogger.i(TAG, "sing-box ${getVersion()} started successfully")
            AppResult.Success(Unit)
        } catch (t: Throwable) {
            VoidRayLogger.e(TAG, "Failed to start sing-box", t)
            stopInternal()
            val err = SingBoxErrorMapper.map(t, "Failed to start sing-box")
            _state.value = EngineState.Error(err.message, t)
            AppResult.Failure(err)
        }
    }

    override suspend fun reload(
        config: EngineConfig,
        platform: VpnPlatformBridge,
    ): AppResult<Unit> = lifecycleMutex.withLock {
        withContext(Dispatchers.IO) {
            val server = commandServer
            if (server == null || _state.value != EngineState.Running) {
                return@withContext startInternal(config, platform)
            }
            try {
                val mapped = configMapper.mapToSingBoxJson(config)
                val configJson = mapped.getOrNull()
                    ?: return@withContext AppResult.Failure(mapped.errorOrNull()!!)

                val checkResult = configMapper.validateWithCore(configJson)
                if (checkResult is AppResult.Failure) {
                    return@withContext checkResult
                }

                server.startOrReloadService(configJson, OverrideOptions())
                activeConfig = config
                VoidRayLogger.i(TAG, "sing-box reloaded configuration")
                AppResult.Success(Unit)
            } catch (t: Throwable) {
                VoidRayLogger.e(TAG, "Reload failed, restarting sing-box cleanly", t)
                stopInternal()
                val err = SingBoxErrorMapper.map(t, "Failed to reload sing-box")
                _state.value = EngineState.Error(err.message, t)
                AppResult.Failure(err)
            }
        }
    }

    override suspend fun onNetworkChanged() {
        withContext(Dispatchers.IO) {
            if (_state.value != EngineState.Running) return@withContext
            runCatching {
                commandServer?.resetNetwork()
                VoidRayLogger.d(TAG, "Called commandServer.resetNetwork() after network change")
            }.onFailure {
                VoidRayLogger.w(TAG, "resetNetwork() failed", it)
            }
        }
    }

    override suspend fun stop() = lifecycleMutex.withLock {
        withContext(Dispatchers.IO) {
            stopInternal()
        }
    }

    override fun isRunning(): Boolean = _state.value == EngineState.Running

    override fun getStatistics(): VpnStatistics = _statistics.value

    override fun getVersion(): String {
        return runCatching { Libbox.version() }.getOrDefault("1.14.0")
    }

    override suspend fun release() {
        stop()
    }

    private fun stopInternal() {
        _state.value = EngineState.Stopping

        statusConnectJob?.cancel()
        statusConnectJob = null

        runCatching { statusClient?.disconnect() }
            .onFailure { VoidRayLogger.w(TAG, "statusClient.disconnect() warning", it) }
        statusClient = null

        // Stop sing-box service FIRST before closing Android TUN file descriptor
        runCatching { commandServer?.closeService() }
            .onFailure { VoidRayLogger.w(TAG, "closeService() warning", it) }

        runCatching { commandServer?.close() }
            .onFailure { VoidRayLogger.w(TAG, "commandServer.close() warning", it) }
        commandServer = null

        runCatching { platformInterface?.shutdown() }
            .onFailure { VoidRayLogger.w(TAG, "platformInterface.shutdown() warning", it) }
        platformInterface = null

        // Safe to close TUN FD now that native core has released it
        runCatching { activePlatformBridge?.closeTun() }
            .onFailure { VoidRayLogger.w(TAG, "closeTun() warning", it) }
        activePlatformBridge = null
        activeConfig = null
        startedAtMs = 0L
        _statistics.value = VpnStatistics()
        _state.value = EngineState.Idle
    }

    private fun startStatusClient() {
        statusConnectJob?.cancel()
        statusConnectJob = engineScope.launch {
            // Brief yield so CommandServer IPC socket is ready
            delay(250L)
            if (!isActive || _state.value != EngineState.Running) return@launch

            val options = CommandClientOptions().apply {
                addCommand(Libbox.CommandStatus)
                statusInterval = Constants.STATS_POLL_INTERVAL_MS
            }

            val handler = object : CommandClientHandler {
                override fun connected() {
                    VoidRayLogger.d(TAG, "sing-box status CommandClient connected")
                }

                override fun disconnected(message: String?) {
                    VoidRayLogger.d(TAG, "sing-box status CommandClient disconnected: ${message.orEmpty()}")
                }

                override fun writeStatus(message: StatusMessage?) {
                    if (message == null) return
                    val now = System.currentTimeMillis()
                    val duration = if (startedAtMs > 0L) (now - startedAtMs).coerceAtLeast(0L) else 0L
                    _statistics.value = VpnStatistics(
                        uploadBytes = message.uplinkTotal.coerceAtLeast(0L),
                        downloadBytes = message.downlinkTotal.coerceAtLeast(0L),
                        uploadSpeedBytesPerSec = message.uplink.coerceAtLeast(0L),
                        downloadSpeedBytesPerSec = message.downlink.coerceAtLeast(0L),
                        connectionsIn = message.connectionsIn.coerceAtLeast(0),
                        connectionsOut = message.connectionsOut.coerceAtLeast(0),
                        connectedDurationMs = duration,
                    )
                }

                override fun writeLogs(messageList: LogIterator?) {
                    if (messageList == null) return
                    while (messageList.hasNext()) {
                        val entry = messageList.next() ?: continue
                        val msg = entry.message ?: continue
                        VoidRayLogger.d("sing-box", msg)
                    }
                }

                override fun clearLogs() = Unit
                override fun setDefaultLogLevel(level: Int) = Unit
                override fun writeGroups(message: OutboundGroupIterator?) = Unit
                override fun writeOutbounds(message: OutboundGroupItemIterator?) = Unit
                override fun initializeClashMode(modeList: StringIterator?, currentMode: String?) = Unit
                override fun updateClashMode(newMode: String?) = Unit
                override fun writeConnectionEvents(events: ConnectionEvents?) = Unit
            }

            runCatching {
                val client = Libbox.newCommandClient(handler, options)
                statusClient = client
                client.connect()
            }.onFailure {
                VoidRayLogger.w(TAG, "Unable to attach libbox CommandClient for live stats", it)
            }
        }
    }

    private fun createCommandServerHandler(platform: VpnPlatformBridge): CommandServerHandler {
        return object : CommandServerHandler {
            override fun serviceStop() {
                platform.onEngineStoppedUnexpectedly("Stopped by sing-box core")
            }

            override fun serviceReload() {
                val cfg = activeConfig ?: return
                engineScope.launch {
                    reload(cfg, platform)
                }
            }

            override fun getSystemProxyStatus(): SystemProxyStatus {
                return SystemProxyStatus().apply {
                    available = false
                    enabled = false
                }
            }

            override fun setSystemProxyEnabled(enabled: Boolean) = Unit

            override fun writeDebugMessage(message: String) {
                VoidRayLogger.d("sing-box", message)
            }

            override fun connectSSHAgent(): Int = -1

            override fun triggerNativeCrash() = Unit
        }
    }

    companion object {
        private const val TAG = "SingBoxEngine"
        private val setupDone = AtomicBoolean(false)

        fun ensureLibboxSetup(context: Context) {
            if (!setupDone.compareAndSet(false, true)) return
            val appCtx = context.applicationContext
            val baseDir = File(appCtx.filesDir, "singbox_base").apply { mkdirs() }
            val workDir = File(appCtx.filesDir, "singbox_work").apply { mkdirs() }
            val tempDir = File(appCtx.cacheDir, "singbox_temp").apply { mkdirs() }

            val options = SetupOptions().apply {
                basePath = baseDir.absolutePath
                workingPath = workDir.absolutePath
                tempPath = tempDir.absolutePath
                fixAndroidStack = true
                logMaxLines = 300L
                debug = BuildConfig.DEBUG
                appVersion = BuildConfig.VERSION_NAME
            }
            try {
                Libbox.setup(options)
                VoidRayLogger.i(TAG, "libbox initialized (version=${runCatching { Libbox.version() }.getOrDefault("unknown")})")
            } catch (t: Throwable) {
                setupDone.set(false)
                throw t
            }
        }
    }
}
