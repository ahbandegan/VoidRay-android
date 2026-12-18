package ir.amirhesambandegan.voidray.services

import android.content.ComponentName
import android.content.Context
import android.service.quicksettings.TileService
import androidx.glance.appwidget.updateAll
import ir.amirhesambandegan.voidray.core.util.VoidRayLogger
import ir.amirhesambandegan.voidray.widget.VoidRayGlanceWidget
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * Keeps system-level entry points ([VoidRayGlanceWidget] and [VoidRayTileService])
 * synchronized whenever VPN state, active server, or session traffic updates.
 */
object VoidRaySystemUiSync {

    private const val TAG = "VoidRaySystemUiSync"
    private val syncScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    fun refreshAll(context: Context) {
        val appContext = context.applicationContext
        requestTileRefresh(appContext)
        refreshWidget(appContext)
    }

    fun refreshWidget(context: Context) {
        val appContext = context.applicationContext
        syncScope.launch {
            runCatching {
                VoidRayGlanceWidget().updateAll(appContext)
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
