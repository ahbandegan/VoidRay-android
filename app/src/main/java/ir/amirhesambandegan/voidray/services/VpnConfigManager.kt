
package ir.amirhesambandegan.voidray.services

import android.content.Context
import androidx.core.content.edit
import ir.amirhesambandegan.voidray.model.VpnConfig
import ir.amirhesambandegan.voidray.model.VpnEngineType

class VpnConfigManager(context: Context) {

    private val preferences = context.getSharedPreferences(
        "voidray_vpn_profiles",
        Context.MODE_PRIVATE
    )

    fun save(config: VpnConfig) {
        preferences.edit {
            putString("id", config.id)
                .putString("name", config.name)
                .putString("server_address", config.serverAddress)
                .putInt("server_port", config.serverPort)
                .putString("engine", config.engineType.name)
                .putString("raw_config", config.rawConfig)
        }
    }

    fun getSavedConfig(): VpnConfig? {
        val rawConfig = preferences.getString(
            "raw_config",
            null
        ) ?: return null

        val engineName = preferences.getString(
            "engine",
            null
        ) ?: return null

        val engineType = runCatching {
            VpnEngineType.valueOf(engineName)
        }.getOrNull() ?: return null

        return VpnConfig(
            id = preferences.getString("id", "") ?: "",
            name = preferences.getString("name", "") ?: "",
            serverAddress = preferences.getString(
                "server_address",
                ""
            ) ?: "",
            serverPort = preferences.getInt(
                "server_port",
                0
            ),
            engineType = engineType,
            rawConfig = rawConfig
        )
    }

    fun clear() {
        preferences.edit { clear() }
    }
}
