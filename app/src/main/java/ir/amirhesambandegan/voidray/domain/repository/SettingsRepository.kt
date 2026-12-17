package ir.amirhesambandegan.voidray.domain.repository

import ir.amirhesambandegan.voidray.domain.model.AppSettings
import ir.amirhesambandegan.voidray.domain.model.LogLevelPreference
import ir.amirhesambandegan.voidray.domain.model.RoutingMode
import ir.amirhesambandegan.voidray.domain.model.SplitTunnelMode
import ir.amirhesambandegan.voidray.domain.model.VpnEngineType
import kotlinx.coroutines.flow.Flow

interface SettingsRepository {
    fun observeSettings(): Flow<AppSettings>
    suspend fun getSettings(): AppSettings
    suspend fun updateSettings(transform: (AppSettings) -> AppSettings)
    suspend fun setSelectedEngine(engine: VpnEngineType)
    suspend fun setAutoConnectOnBoot(enabled: Boolean)
    suspend fun setReconnectOnNetworkChange(enabled: Boolean)
    suspend fun setIpv6Enabled(enabled: Boolean)
    suspend fun setIpv6BlockLeak(enabled: Boolean)
    suspend fun setBypassLan(enabled: Boolean)
    suspend fun setDnsServers(primary: String, secondary: String)
    suspend fun setMtu(mtu: Int)
    suspend fun setSplitTunnel(mode: SplitTunnelMode, packages: Set<String>)
    suspend fun setEnableSniffing(enabled: Boolean)
    suspend fun setEnableFakeDns(enabled: Boolean)
    suspend fun setRoutingMode(mode: RoutingMode)
    suspend fun setLogLevel(level: LogLevelPreference)
    suspend fun setPingTestUrl(url: String)
    suspend fun resetDefaults()
}
