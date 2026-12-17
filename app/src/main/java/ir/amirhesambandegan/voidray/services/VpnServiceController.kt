
package ir.amirhesambandegan.voidray.services

import android.content.Context
import android.content.Intent
import android.net.VpnService
import androidx.core.content.ContextCompat
import ir.amirhesambandegan.voidray.model.VpnConfig

class VpnServiceController(
    private val context: Context
) {

    fun prepare(): Intent? {
        return VpnService.prepare(context)
    }

    fun connect(config: VpnConfig) {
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
        val intent = Intent(
            context,
            VoidRayVpnService::class.java
        ).apply {
            action = VoidRayVpnService.ACTION_DISCONNECT
        }

        context.startService(intent)
    }
}
