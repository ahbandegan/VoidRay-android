package ir.amirhesambandegan.voidray.data.repository

import ir.amirhesambandegan.voidray.core.util.VoidRayLogLevel
import ir.amirhesambandegan.voidray.core.util.VoidRayLogger
import ir.amirhesambandegan.voidray.data.local.preferences.SettingsDataStore
import ir.amirhesambandegan.voidray.domain.model.AppSettings
import ir.amirhesambandegan.voidray.domain.model.LogLevelPreference
import ir.amirhesambandegan.voidray.domain.model.RoutingMode
import ir.amirhesambandegan.voidray.domain.model.SplitTunnelMode
import ir.amirhesambandegan.voidray.domain.model.VpnEngineType
import ir.amirhesambandegan.voidray.domain.repository.SettingsRepository
import kotlinx.coroutines.flow.Flow

class SettingsRepositoryImpl(
    private val dataStore: SettingsDataStore,
) : SettingsRepository {

    override fun observeSettings(): Flow<AppSettings> = dataStore.settingsFlow

    override suspend fun getSettings(): AppSettings = dataStore.getSettings()

    override suspend fun updateSettings(transform: (AppSettings) -> AppSettings) {
        dataStore.update(transform)
        applyLogLevel(dataStore.getSettings().logLevel)
    }

    override suspend fun setSelectedEngine(engine: VpnEngineType) {
        dataStore.update { it.copy(selectedEngine = engine) }
    }

    override suspend fun setAutoConnectOnBoot(enabled: Boolean) {
        dataStore.update { it.copy(autoConnectOnBoot = enabled) }
    }

    override suspend fun setReconnectOnNetworkChange(enabled: Boolean) {
        dataStore.update { it.copy(reconnectOnNetworkChange = enabled) }
    }

    override suspend fun setIpv6Enabled(enabled: Boolean) {
        dataStore.update { it.copy(ipv6Enabled = enabled) }
    }

    override suspend fun setIpv6BlockLeak(enabled: Boolean) {
        dataStore.update { it.copy(ipv6BlockLeak = enabled) }
    }

    override suspend fun setBypassLan(enabled: Boolean) {
        dataStore.update { it.copy(bypassLan = enabled) }
    }

    override suspend fun setDnsServers(primary: String, secondary: String) {
        dataStore.update { it.copy(dnsPrimary = primary.trim(), dnsSecondary = secondary.trim()) }
    }

    override suspend fun setMtu(mtu: Int) {
        dataStore.update { it.copy(mtu = mtu) }
    }

    override suspend fun setSplitTunnel(mode: SplitTunnelMode, packages: Set<String>) {
        dataStore.update { it.copy(splitTunnelMode = mode, splitTunnelPackages = packages) }
    }

    override suspend fun setEnableSniffing(enabled: Boolean) {
        dataStore.update { it.copy(enableSniffing = enabled) }
    }

    override suspend fun setEnableFakeDns(enabled: Boolean) {
        dataStore.update { it.copy(enableFakeDns = enabled) }
    }

    override suspend fun setRoutingMode(mode: RoutingMode) {
        dataStore.update { it.copy(routingMode = mode) }
    }

    override suspend fun setLogLevel(level: LogLevelPreference) {
        dataStore.update { it.copy(logLevel = level) }
        applyLogLevel(level)
    }

    override suspend fun setPingTestUrl(url: String) {
        dataStore.update { it.copy(pingTestUrl = url.trim()) }
    }

    override suspend fun resetDefaults() {
        dataStore.resetDefaults()
    }

    private fun applyLogLevel(level: LogLevelPreference) {
        VoidRayLogger.minLevel = when (level) {
            LogLevelPreference.ERROR -> VoidRayLogLevel.ERROR
            LogLevelPreference.WARN -> VoidRayLogLevel.WARN
            LogLevelPreference.INFO -> VoidRayLogLevel.INFO
            LogLevelPreference.DEBUG -> VoidRayLogLevel.DEBUG
        }
    }
}
