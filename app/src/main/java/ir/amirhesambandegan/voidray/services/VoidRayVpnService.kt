
package ir.amirhesambandegan.voidray.services

import android.content.Intent
import android.net.VpnService
import android.os.ParcelFileDescriptor
import ir.amirhesambandegan.voidray.engine.VpnEngine
import ir.amirhesambandegan.voidray.model.VpnConfig
import ir.amirhesambandegan.voidray.model.VpnEngineType
import ir.amirhesambandegan.voidray.vpn.engine.VpnEngineFactory
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class VoidRayVpnService : VpnService() {

    companion object {
        const val ACTION_CONNECT =
            "ir.amirhesambandegan.voidray.CONNECT"

        const val ACTION_DISCONNECT =
            "ir.amirhesambandegan.voidray.DISCONNECT"

        const val EXTRA_CONFIG =
            "vpn_config"

        const val EXTRA_ENGINE =
            "vpn_engine"
    }

    private val serviceScope =
        CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private lateinit var notificationManager:
            VpnNotificationManager

    private var engine: VpnEngine? = null

    private var tunInterface: ParcelFileDescriptor? = null

    override fun onCreate() {
        super.onCreate()

        notificationManager =
            VpnNotificationManager(this)
    }

    override fun onStartCommand(
        intent: Intent?,
        flags: Int,
        startId: Int
    ): Int {

        when (intent?.action) {

            ACTION_CONNECT -> {
                val rawConfig =
                    intent.getStringExtra(EXTRA_CONFIG)

                val engineName =
                    intent.getStringExtra(EXTRA_ENGINE)

                if (rawConfig.isNullOrBlank() ||
                    engineName.isNullOrBlank()
                ) {
                    stopSelf(startId)
                    return START_NOT_STICKY
                }

                startForeground(
                    VpnNotificationManager.NOTIFICATION_ID,
                    notificationManager.build(
                        "VoidRay",
                        "Connecting...",
                        false
                    )
                )

                serviceScope.launch {
                    connect(rawConfig, engineName)
                }
            }

            ACTION_DISCONNECT -> {
                serviceScope.launch {
                    disconnect()
                }
            }
        }

        return START_NOT_STICKY
    }

    private suspend fun connect(
        rawConfig: String,
        engineName: String
    ) = withContext(Dispatchers.IO) {

        try {
            disconnectInternal()

            val engineType = VpnEngineType.valueOf(engineName)

            val config = VpnConfig(
                id = "active",
                name = "VoidRay Server",
                serverAddress = "",
                serverPort = 0,
                engineType = engineType,
                rawConfig = rawConfig
            )

            val tun = Builder()
                .setSession("VoidRay")
                .setMtu(1500)
                .addAddress("10.111.0.1", 30)
                .addRoute("0.0.0.0", 0)
                .addDnsServer("1.1.1.1")
                .establish()
                ?: error("Unable to establish VPN interface")

            tunInterface = tun

            val selectedEngine =
                VpnEngineFactory.create(engineType)

            engine = selectedEngine

            selectedEngine.start(
                config = config,
                tunFd = tun.fd,
                protectSocket = { socketFd ->
                    protect(socketFd)
                }
            )

            notificationManager.show(
                title = "VoidRay Connected",
                message = "VPN connection is active",
                connected = true
            )

        } catch (error: Exception) {

            disconnectInternal()

            notificationManager.show(
                title = "VoidRay Error",
                message = error.message ?: "Connection failed",
                connected = false
            )

            stopSelf()
        }
    }

    private suspend fun disconnect() {
        withContext(Dispatchers.IO) {
            disconnectInternal()
        }

        notificationManager.cancel()
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    private suspend fun disconnectInternal() {
        try {
            engine?.stop()
        } finally {
            engine = null
            tunInterface?.close()
            tunInterface = null
        }
    }

    override fun onRevoke() {
        serviceScope.launch {
            disconnect()
        }

        super.onRevoke()
    }

    override fun onDestroy() {
        serviceScope.cancel()

        runCatching {
            tunInterface?.close()
        }

        tunInterface = null

        super.onDestroy()
    }
}
