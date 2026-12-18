package ir.amirhesambandegan.voidray.services

import android.app.PendingIntent
import android.content.Intent
import android.graphics.drawable.Icon
import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import ir.amirhesambandegan.voidray.MainActivity
import ir.amirhesambandegan.voidray.R
import ir.amirhesambandegan.voidray.core.util.VoidRayLogger
import ir.amirhesambandegan.voidray.domain.model.ServerProfile
import ir.amirhesambandegan.voidray.domain.model.VpnConnectionState
import ir.amirhesambandegan.voidray.domain.repository.ProfileRepository
import ir.amirhesambandegan.voidray.domain.repository.VpnRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch
import org.koin.core.context.GlobalContext

/**
 * Android Quick Settings status-bar tile (`TileService`) allowing one-tap VPN activation
 * directly from the notification shade, just like v2rayNG.
 */
class VoidRayTileService : TileService() {

    private val tileScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var stateCollectorJob: Job? = null

    override fun onTileAdded() {
        super.onTileAdded()
        renderTileSnapshot()
    }

    override fun onStartListening() {
        super.onStartListening()
        val koin = GlobalContext.getOrNull()
        if (koin == null) {
            renderFallbackTile()
            return
        }

        val stateHolder = koin.get<VpnStateHolder>()
        val profileRepository = koin.get<ProfileRepository>()

        stateCollectorJob?.cancel()
        stateCollectorJob = tileScope.launch {
            combine(
                stateHolder.connectionState,
                profileRepository.observeSelectedProfile(),
            ) { state, profile ->
                state to profile
            }.collect { (state, profile) ->
                updateTileUi(state, profile)
            }
        }
    }

    override fun onStopListening() {
        stateCollectorJob?.cancel()
        stateCollectorJob = null
        super.onStopListening()
    }

    override fun onClick() {
        super.onClick()
        val koin = GlobalContext.getOrNull()
        if (koin == null) {
            openMainActivity(autoConnect = true)
            return
        }

        val stateHolder = koin.get<VpnStateHolder>()
        val vpnRepository = koin.get<VpnRepository>()
        val profileRepository = koin.get<ProfileRepository>()
        val serviceController = koin.get<VpnServiceController>()

        val currentState = stateHolder.connectionState.value
        if (currentState.isActive) {
            VoidRayLogger.i(TAG, "Quick Settings tile -> disconnect")
            tileScope.launch(Dispatchers.IO) {
                vpnRepository.disconnect()
                VoidRaySystemUiSync.refreshWidget(applicationContext)
            }
            return
        }

        tileScope.launch(Dispatchers.IO) {
            val selectedProfile = profileRepository.getSelectedProfile()
            if (selectedProfile == null || !serviceController.hasPermission()) {
                VoidRayLogger.i(TAG, "Quick Settings tile -> opening MainActivity for permission/profile")
                launch(Dispatchers.Main) {
                    openMainActivity(autoConnect = selectedProfile != null)
                }
                return@launch
            }

            VoidRayLogger.i(TAG, "Quick Settings tile -> connect (${selectedProfile.name})")
            vpnRepository.connect(selectedProfile.id)
            VoidRaySystemUiSync.refreshWidget(applicationContext)
        }
    }

    override fun onDestroy() {
        stateCollectorJob?.cancel()
        tileScope.cancel()
        super.onDestroy()
    }

    private fun renderTileSnapshot() {
        val koin = GlobalContext.getOrNull() ?: return renderFallbackTile()
        val state = koin.get<VpnStateHolder>().connectionState.value
        val profileRepo = koin.get<ProfileRepository>()
        tileScope.launch(Dispatchers.IO) {
            val selected = runCatching { profileRepo.getSelectedProfile() }.getOrNull()
            launch(Dispatchers.Main) {
                updateTileUi(state, selected)
            }
        }
    }

    private fun renderFallbackTile() {
        val tile = qsTile ?: return
        tile.label = getString(R.string.qs_tile_label)
        tile.icon = Icon.createWithResource(this, R.drawable.ic_vpn_notification)
        tile.state = Tile.STATE_INACTIVE
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            tile.subtitle = "Disconnected"
        }
        tile.updateTile()
    }

    private fun updateTileUi(
        state: VpnConnectionState,
        selectedProfile: ServerProfile?,
    ) {
        val tile = qsTile ?: return
        tile.label = getString(R.string.qs_tile_label)
        tile.icon = Icon.createWithResource(this, R.drawable.ic_vpn_notification)

        when (state) {
            is VpnConnectionState.Connected -> {
                tile.state = Tile.STATE_ACTIVE
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    tile.subtitle = state.serverName
                }
            }

            is VpnConnectionState.Connecting,
            is VpnConnectionState.Reconnecting,
            is VpnConnectionState.Preparing,
            -> {
                tile.state = Tile.STATE_ACTIVE
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    tile.subtitle = "Connecting…"
                }
            }

            is VpnConnectionState.Disconnecting -> {
                tile.state = Tile.STATE_INACTIVE
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    tile.subtitle = "Stopping…"
                }
            }

            is VpnConnectionState.Error -> {
                tile.state = Tile.STATE_INACTIVE
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    tile.subtitle = "Error"
                }
            }

            is VpnConnectionState.Disconnected -> {
                tile.state = Tile.STATE_INACTIVE
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    tile.subtitle = selectedProfile?.name ?: "Disconnected"
                }
            }
        }

        tile.updateTile()
    }

    private fun openMainActivity(autoConnect: Boolean) {
        val intent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(MainActivity.EXTRA_AUTO_CONNECT, autoConnect)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            val pendingIntent = PendingIntent.getActivity(
                this,
                REQUEST_CODE_OPEN_APP,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
            startActivityAndCollapse(pendingIntent)
        } else {
            @Suppress("DEPRECATION")
            startActivityAndCollapse(intent)
        }
    }

    companion object {
        private const val TAG = "VoidRayTileService"
        private const val REQUEST_CODE_OPEN_APP = 3001
    }
}
