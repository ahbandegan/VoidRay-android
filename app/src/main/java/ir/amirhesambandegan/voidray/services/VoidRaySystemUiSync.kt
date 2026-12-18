package ir.amirhesambandegan.voidray.services

import android.content.ComponentName
import android.content.Context
import android.service.quicksettings.TileService
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.glance.appwidget.state.updateAppWidgetState
import androidx.glance.state.PreferencesGlanceStateDefinition
import ir.amirhesambandegan.voidray.core.util.VoidRayLogger
import ir.amirhesambandegan.voidray.domain.model.VpnConnectionState
import ir.amirhesambandegan.voidray.domain.repository.ProfileRepository
import ir.amirhesambandegan.voidray.widget.VoidRayGlanceWidget
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.koin.core.context.GlobalContext
import java.util.concurrent.atomic.AtomicLong

/**
 * Keeps system-level entry points ([VoidRayGlanceWidget] and [VoidRayTileService])
 * synchronized whenever VPN state, active server, or session traffic updates.
 */
object VoidRaySystemUiSync {

    private const val TAG = "VoidRaySystemUiSync"
    private val syncScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val widgetUpdateMutex = Mutex()
    private val revisionCounter = AtomicLong(0L)

    fun refreshAll(context: Context) {
        val appContext = context.applicationContext
        requestTileRefresh(appContext)
        refreshWidget(appContext)
    }

    fun refreshWidget(context: Context) {
        val appContext = context.applicationContext
        syncScope.launch {
            refreshWidgetNow(appContext)
        }
    }

    suspend fun refreshWidgetNow(context: Context) {
        val appContext = context.applicationContext
        widgetUpdateMutex.withLock {
            runCatching {
                val manager = GlanceAppWidgetManager(appContext)
                val glanceIds = manager.getGlanceIds(VoidRayGlanceWidget::class.java)
                if (glanceIds.isEmpty()) return@runCatching

                val koin = GlobalContext.getOrNull()
                val state = runCatching { koin?.get<VpnStateHolder>()?.connectionState?.value }.getOrNull()
                    ?: VpnConnectionState.Disconnected
                val profile = runCatching { koin?.get<ProfileRepository>()?.getSelectedProfile() }.getOrNull()
                val revision = revisionCounter.incrementAndGet()

                val statusKey = when (state) {
                    is VpnConnectionState.Connected -> "connected"
                    is VpnConnectionState.Connecting,
                    is VpnConnectionState.Preparing,
                    -> "connecting"
                    is VpnConnectionState.Reconnecting -> "reconnecting"
                    is VpnConnectionState.Disconnecting -> "disconnecting"
                    is VpnConnectionState.Error -> "error"
                    is VpnConnectionState.Disconnected -> "disconnected"
                }
                val serverName = when (state) {
                    is VpnConnectionState.Connected -> state.serverName
                    is VpnConnectionState.Connecting -> state.serverName
                    is VpnConnectionState.Reconnecting -> state.serverName
                    else -> profile?.name.orEmpty()
                }

                val widget = VoidRayGlanceWidget()
                for (glanceId in glanceIds) {
                    updateAppWidgetState(appContext, PreferencesGlanceStateDefinition, glanceId) { prefs ->
                        prefs.toMutablePreferences().apply {
                            this[VoidRayGlanceWidget.KEY_STATUS] = statusKey
                            this[VoidRayGlanceWidget.KEY_SERVER_NAME] = serverName
                            this[VoidRayGlanceWidget.KEY_REVISION] = revision
                        }
                    }
                    widget.update(appContext, glanceId)
                }
            }.onFailure { t ->
                VoidRayLogger.w(TAG, "Glance widget update skipped", t)
            }
        }
    }

    fun requestTileRefresh(context: Context) {
        val appContext = context.applicationContext
        runCatching {
            TileService.requestListeningState(
                appContext,
                ComponentName(appContext, VoidRayTileService::class.java),
            )
        }.onFailure { t ->
            VoidRayLogger.w(TAG, "QS tile refresh request skipped", t)
        }
    }
}
