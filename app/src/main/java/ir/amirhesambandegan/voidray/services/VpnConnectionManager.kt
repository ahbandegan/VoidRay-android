package ir.amirhesambandegan.voidray.services

import android.content.Context
import android.content.Intent
import androidx.core.content.ContextCompat
import ir.amirhesambandegan.voidray.model.VpnConfig
import ir.amirhesambandegan.voidray.state.VpnConnectionState
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

class VpnConnectionManager(
    private val context: Context
) {

    private val _state =
        MutableStateFlow<VpnConnectionState>(
            VpnConnectionState.Disconnected
        )

    val state: StateFlow<VpnConnectionState> =
        _state.asStateFlow()

    fun connect(config: VpnConfig) {

        _state.value = VpnConnectionState.Connecting

        val intent = Intent(
            context,
            VoidRayVpnService::class.java
        ).apply {
            action = VoidRayVpnService.ACTION_CONNECT

            putExtra(
                VoidRayVpnService.EXTRA_CONFIG,
                config.rawConfig
            )

            putExtra(
                VoidRayVpnService.EXTRA_ENGINE,
                config.engineType.name
            )
        }

        ContextCompat.startForegroundService(
            context,
            intent
        )
    }

    fun disconnect() {

        _state.value =
            VpnConnectionState.Disconnecting()

        val intent = Intent(
            context,
            VoidRayVpnService::class.java
        ).apply {
            action = VoidRayVpnService.ACTION_DISCONNECT
        }

        context.startService(intent)
    }
}
