package ir.amirhesambandegan.voidray.data.local.preferences

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import ir.amirhesambandegan.voidray.BuildConfig
import ir.amirhesambandegan.voidray.core.common.Constants
import ir.amirhesambandegan.voidray.core.util.VoidRayLogger
import ir.amirhesambandegan.voidray.domain.model.AppSettings
import ir.amirhesambandegan.voidray.domain.model.LogLevelPreference
import ir.amirhesambandegan.voidray.domain.model.RoutingMode
import ir.amirhesambandegan.voidray.domain.model.SplitTunnelMode
import ir.amirhesambandegan.voidray.domain.model.VpnEngineType
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import java.io.IOException

private val Context.voidRaySettingsDataStore: DataStore<Preferences> by preferencesDataStore(
    name = Constants.SETTINGS_DATASTORE_NAME,
)

class SettingsDataStore(
    private val context: Context,
) {

    private val defaultEngine: VpnEngineType = VpnEngineType.fromConfigKey(BuildConfig.ENGINE)

    private object Keys {
        val SELECTED_ENGINE = stringPreferencesKey("selected_engine")
        val AUTO_CONNECT_ON_BOOT = booleanPreferencesKey("auto_connect_on_boot")
        val RECONNECT_ON_NETWORK_CHANGE = booleanPreferencesKey("reconnect_on_network_change")
        val IPV6_ENABLED = booleanPreferencesKey("ipv6_enabled")
        val IPV6_BLOCK_LEAK = booleanPreferencesKey("ipv6_block_leak")
        val BYPASS_LAN = booleanPreferencesKey("bypass_lan")
        val DNS_PRIMARY = stringPreferencesKey("dns_primary")
        val DNS_SECONDARY = stringPreferencesKey("dns_secondary")
        val MTU = intPreferencesKey("mtu")
        val SPLIT_TUNNEL_MODE = stringPreferencesKey("split_tunnel_mode")
        val SPLIT_TUNNEL_PACKAGES = stringSetPreferencesKey("split_tunnel_packages")
        val ENABLE_SNIFFING = booleanPreferencesKey("enable_sniffing")
        val ENABLE_FAKE_DNS = booleanPreferencesKey("enable_fake_dns")
        val ROUTING_MODE = stringPreferencesKey("routing_mode")
        val LOG_LEVEL = stringPreferencesKey("log_level")
        val PING_TEST_URL = stringPreferencesKey("ping_test_url")
    }

    val settingsFlow: Flow<AppSettings> = context.voidRaySettingsDataStore.data
        .catch { cause ->
            if (cause is IOException) {
                VoidRayLogger.w(TAG, "Error reading settings DataStore; emitting defaults", cause)
                emit(emptyPreferences())
            } else {
                throw cause
            }
        }
        .map { prefs -> mapPreferences(prefs) }

    suspend fun getSettings(): AppSettings = settingsFlow.first()

    suspend fun update(transform: (AppSettings) -> AppSettings) {
        context.voidRaySettingsDataStore.edit { prefs ->
            val updated = transform(mapPreferences(prefs))
            prefs[Keys.SELECTED_ENGINE] = updated.selectedEngine.name
            prefs[Keys.AUTO_CONNECT_ON_BOOT] = updated.autoConnectOnBoot
            prefs[Keys.RECONNECT_ON_NETWORK_CHANGE] = updated.reconnectOnNetworkChange
            prefs[Keys.IPV6_ENABLED] = updated.ipv6Enabled
            prefs[Keys.IPV6_BLOCK_LEAK] = updated.ipv6BlockLeak
            prefs[Keys.BYPASS_LAN] = updated.bypassLan
            prefs[Keys.DNS_PRIMARY] = updated.dnsPrimary.ifBlank { Constants.DEFAULT_DNS_PRIMARY }
            prefs[Keys.DNS_SECONDARY] = updated.dnsSecondary.ifBlank { Constants.DEFAULT_DNS_SECONDARY }
            prefs[Keys.MTU] = updated.validatedMtu()
            prefs[Keys.SPLIT_TUNNEL_MODE] = updated.splitTunnelMode.name
            prefs[Keys.SPLIT_TUNNEL_PACKAGES] = updated.splitTunnelPackages
            prefs[Keys.ENABLE_SNIFFING] = updated.enableSniffing
            prefs[Keys.ENABLE_FAKE_DNS] = updated.enableFakeDns
            prefs[Keys.ROUTING_MODE] = updated.routingMode.name
            prefs[Keys.LOG_LEVEL] = updated.logLevel.name
            prefs[Keys.PING_TEST_URL] = updated.pingTestUrl.ifBlank { Constants.DEFAULT_PING_URL }
        }
    }

    suspend fun resetDefaults() {
        context.voidRaySettingsDataStore.edit { it.clear() }
    }

    private fun mapPreferences(prefs: Preferences): AppSettings {
        return AppSettings(
            selectedEngine = prefs[Keys.SELECTED_ENGINE]
                ?.let { runCatching { VpnEngineType.valueOf(it) }.getOrNull() }
                ?: defaultEngine,
            autoConnectOnBoot = prefs[Keys.AUTO_CONNECT_ON_BOOT] ?: false,
            reconnectOnNetworkChange = prefs[Keys.RECONNECT_ON_NETWORK_CHANGE] ?: true,
            ipv6Enabled = prefs[Keys.IPV6_ENABLED] ?: false,
            ipv6BlockLeak = prefs[Keys.IPV6_BLOCK_LEAK] ?: true,
            bypassLan = prefs[Keys.BYPASS_LAN] ?: true,
            dnsPrimary = prefs[Keys.DNS_PRIMARY] ?: Constants.DEFAULT_DNS_PRIMARY,
            dnsSecondary = prefs[Keys.DNS_SECONDARY] ?: Constants.DEFAULT_DNS_SECONDARY,
            mtu = (prefs[Keys.MTU] ?: Constants.DEFAULT_MTU)
                .coerceIn(Constants.MIN_MTU, Constants.MAX_MTU),
            splitTunnelMode = prefs[Keys.SPLIT_TUNNEL_MODE]
                ?.let { runCatching { SplitTunnelMode.valueOf(it) }.getOrNull() }
                ?: SplitTunnelMode.DISABLED,
            splitTunnelPackages = prefs[Keys.SPLIT_TUNNEL_PACKAGES] ?: emptySet(),
            enableSniffing = prefs[Keys.ENABLE_SNIFFING] ?: true,
            enableFakeDns = prefs[Keys.ENABLE_FAKE_DNS] ?: false,
            routingMode = prefs[Keys.ROUTING_MODE]
                ?.let { runCatching { RoutingMode.valueOf(it) }.getOrNull() }
                ?: RoutingMode.BYPASS_LAN,
            logLevel = prefs[Keys.LOG_LEVEL]
                ?.let { runCatching { LogLevelPreference.valueOf(it) }.getOrNull() }
                ?: LogLevelPreference.WARN,
            pingTestUrl = prefs[Keys.PING_TEST_URL] ?: Constants.DEFAULT_PING_URL,
        )
    }

    companion object {
        private const val TAG = "SettingsDataStore"
    }
}
