package ir.amirhesambandegan.voidray.widget

import android.content.Context
import android.content.Intent
import androidx.glance.GlanceId
import androidx.glance.action.ActionParameters
import androidx.glance.appwidget.action.ActionCallback
import ir.amirhesambandegan.voidray.MainActivity
import ir.amirhesambandegan.voidray.core.util.VoidRayLogger
import ir.amirhesambandegan.voidray.domain.repository.ProfileRepository
import ir.amirhesambandegan.voidray.domain.repository.VpnRepository
import ir.amirhesambandegan.voidray.services.VoidRaySystemUiSync
import ir.amirhesambandegan.voidray.services.VpnServiceController
import ir.amirhesambandegan.voidray.services.VpnStateHolder
import org.koin.core.context.GlobalContext

/**
 * Glance [ActionCallback] triggered when the user taps the power button on [VoidRayGlanceWidget].
 * Connects or disconnects immediately in the background when VPN permission is already granted,
 * or opens [MainActivity] to request VPN permission / select a profile.
 */
class ToggleVpnWidgetAction : ActionCallback {

    override suspend fun onAction(
        context: Context,
        glanceId: GlanceId,
        parameters: ActionParameters,
    ) {
        val koin = GlobalContext.getOrNull()
        if (koin == null) {
            launchMainActivity(context, autoConnect = true)
            return
        }

        val stateHolder = koin.get<VpnStateHolder>()
        val vpnRepository = koin.get<VpnRepository>()
        val profileRepository = koin.get<ProfileRepository>()
        val serviceController = koin.get<VpnServiceController>()

        val currentState = stateHolder.connectionState.value
        if (currentState.isActive) {
            VoidRayLogger.i(TAG, "Widget toggle -> disconnect")
            vpnRepository.disconnect()
            VoidRaySystemUiSync.requestTileRefresh(context)
            VoidRaySystemUiSync.refreshWidgetNow(context)
            return
        }

        val selectedProfile = profileRepository.getSelectedProfile()
        if (selectedProfile == null || !serviceController.hasPermission()) {
            VoidRayLogger.i(TAG, "Widget toggle -> launching MainActivity for permission/profile")
            launchMainActivity(context, autoConnect = selectedProfile != null)
            return
        }

        VoidRayLogger.i(TAG, "Widget toggle -> connect (${selectedProfile.name})")
        vpnRepository.connect(selectedProfile.id)
        VoidRaySystemUiSync.requestTileRefresh(context)
        VoidRaySystemUiSync.refreshWidgetNow(context)
    }

    private fun launchMainActivity(context: Context, autoConnect: Boolean) {
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(MainActivity.EXTRA_AUTO_CONNECT, autoConnect)
        }
        context.startActivity(intent)
    }

    companion object {
        private const val TAG = "VoidRayWidgetAction"
    }
}
