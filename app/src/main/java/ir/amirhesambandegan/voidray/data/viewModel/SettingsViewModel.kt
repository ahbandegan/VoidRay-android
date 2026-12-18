package ir.amirhesambandegan.voidray.data.viewModel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import ir.amirhesambandegan.voidray.core.util.VoidRayLogEntry
import ir.amirhesambandegan.voidray.domain.model.AppSettings
import ir.amirhesambandegan.voidray.domain.model.LogLevelPreference
import ir.amirhesambandegan.voidray.domain.model.RoutingMode
import ir.amirhesambandegan.voidray.domain.model.SplitTunnelMode
import ir.amirhesambandegan.voidray.domain.model.VpnConnectionState
import ir.amirhesambandegan.voidray.domain.model.VpnEngineType
import ir.amirhesambandegan.voidray.domain.usecase.ManageSettingsUseCase
import ir.amirhesambandegan.voidray.domain.usecase.ObserveVpnLogsUseCase
import ir.amirhesambandegan.voidray.domain.usecase.ObserveVpnStateUseCase
import ir.amirhesambandegan.voidray.domain.usecase.ReconnectVpnUseCase
import ir.amirhesambandegan.voidray.engine.api.VpnEngineFactory
import ir.amirhesambandegan.voidray.platform.DeviceInfo
import ir.amirhesambandegan.voidray.platform.DeviceInfoProvider
import ir.amirhesambandegan.voidray.platform.InstalledAppInfo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class SettingsViewModel(
    private val manageSettings: ManageSettingsUseCase,
    observeVpnState: ObserveVpnStateUseCase,
    private val observeVpnLogs: ObserveVpnLogsUseCase,
    private val reconnectVpn: ReconnectVpnUseCase,
    private val engineFactory: VpnEngineFactory,
    private val deviceInfoProvider: DeviceInfoProvider,
) : ViewModel() {

    val settings: StateFlow<AppSettings> = manageSettings.observe()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), AppSettings(selectedEngine = engineFactory.activeFlavorEngine))

    val vpnState: StateFlow<VpnConnectionState> = observeVpnState()
    val logs: StateFlow<List<VoidRayLogEntry>> = observeVpnLogs()

    val activeFlavorEngine: VpnEngineType = engineFactory.activeFlavorEngine
    val nativeEngineVersion: String by lazy { engineFactory.getActiveEngineVersion() }
    val deviceInfo: DeviceInfo by lazy { deviceInfoProvider.getDeviceInfo() }

    private val _installedApps = MutableStateFlow<List<InstalledAppInfo>>(emptyList())
    val installedApps: StateFlow<List<InstalledAppInfo>> = _installedApps.asStateFlow()

    private val _isLoadingApps = MutableStateFlow(false)
    val isLoadingApps: StateFlow<Boolean> = _isLoadingApps.asStateFlow()

    private val _message = MutableSharedFlow<String>(extraBufferCapacity = 4)
    val message: SharedFlow<String> = _message.asSharedFlow()

    fun selectEngine(engine: VpnEngineType) {
        if (engine != activeFlavorEngine) {
            val activeLabel = if (activeFlavorEngine == VpnEngineType.SING_BOX) "sing-box" else "Xray"
            val requestedLabel = if (engine == VpnEngineType.SING_BOX) "sing-box" else "Xray"
            viewModelScope.launch {
                _message.emit("This APK flavor bundles $activeLabel. Install the $requestedLabel build to switch engines.")
            }
            return
        }
        viewModelScope.launch {
            manageSettings.update { it.copy(selectedEngine = engine) }
        }
    }

    fun setAutoConnectOnBoot(enabled: Boolean) {
        viewModelScope.launch {
            manageSettings.update { it.copy(autoConnectOnBoot = enabled) }
        }
    }

    fun setReconnectOnNetworkChange(enabled: Boolean) {
        viewModelScope.launch {
            manageSettings.update { it.copy(reconnectOnNetworkChange = enabled) }
        }
    }

    fun updateDnsAndRouting(
        dnsPrimary: String,
        dnsSecondary: String,
        routingMode: RoutingMode,
        mtu: Int,
        ipv6Enabled: Boolean,
        enableSniffing: Boolean,
        enableFakeDns: Boolean,
    ) {
        viewModelScope.launch {
            manageSettings.update {
                it.copy(
                    dnsPrimary = dnsPrimary.trim(),
                    dnsSecondary = dnsSecondary.trim(),
                    routingMode = routingMode,
                    bypassLan = routingMode != RoutingMode.GLOBAL,
                    mtu = mtu,
                    ipv6Enabled = ipv6Enabled,
                    enableSniffing = enableSniffing,
                    enableFakeDns = enableFakeDns,
                )
            }
            if (vpnState.value is VpnConnectionState.Connected) {
                reconnectVpn()
                _message.emit("DNS & routing saved. Reconnecting VPN...")
            } else {
                _message.emit("DNS & routing settings saved")
            }
        }
    }

    fun loadInstalledApps(includeSystemApps: Boolean = false) {
        viewModelScope.launch {
            _isLoadingApps.value = true
            val apps = withContext(Dispatchers.IO) {
                deviceInfoProvider.getInstalledApps(includeSystemApps = includeSystemApps)
            }
            _installedApps.value = apps
            _isLoadingApps.value = false
        }
    }

    fun setSplitTunnelMode(mode: SplitTunnelMode) {
        viewModelScope.launch {
            manageSettings.update { it.copy(splitTunnelMode = mode) }
        }
    }

    fun toggleSplitTunnelPackage(packageName: String) {
        viewModelScope.launch {
            manageSettings.update { current ->
                val updated = if (packageName in current.splitTunnelPackages) {
                    current.splitTunnelPackages - packageName
                } else {
                    current.splitTunnelPackages + packageName
                }
                val mode = if (updated.isNotEmpty() && current.splitTunnelMode == SplitTunnelMode.DISABLED) {
                    SplitTunnelMode.EXCLUDE_APPS
                } else {
                    current.splitTunnelMode
                }
                current.copy(
                    splitTunnelMode = mode,
                    splitTunnelPackages = updated,
                )
            }
        }
    }

    fun setLogLevel(level: LogLevelPreference) {
        viewModelScope.launch {
            manageSettings.update { it.copy(logLevel = level) }
        }
    }

    fun clearLogs() {
        observeVpnLogs.clear()
        viewModelScope.launch { _message.emit("Logs cleared") }
    }

    fun resetDefaults() {
        viewModelScope.launch {
            manageSettings.resetDefaults()
            _message.emit("Settings reset to defaults")
        }
    }
}
