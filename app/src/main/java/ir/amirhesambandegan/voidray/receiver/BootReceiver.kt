package ir.amirhesambandegan.voidray.receiver

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import ir.amirhesambandegan.voidray.core.util.VoidRayLogger
import ir.amirhesambandegan.voidray.domain.repository.ProfileRepository
import ir.amirhesambandegan.voidray.domain.repository.SettingsRepository
import ir.amirhesambandegan.voidray.services.VpnServiceController
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import org.koin.core.component.KoinComponent
import org.koin.core.component.inject

/**
 * Handles `ACTION_BOOT_COMPLETED` to safely auto-connect VPN only when:
 * 1. The user explicitly enabled `autoConnectOnBoot` in settings.
 * 2. VPN permission was already granted previously (`VpnService.prepare(context) == null`).
 * 3. A valid selected profile exists in encrypted storage.
 */
class BootReceiver : BroadcastReceiver(), KoinComponent {

    private val settingsRepository: SettingsRepository by inject()
    private val profileRepository: ProfileRepository by inject()
    private val serviceController: VpnServiceController by inject()

    override fun onReceive(context: Context, intent: Intent?) {
        if (intent?.action != Intent.ACTION_BOOT_COMPLETED) {
            return
        }

        val pendingResult = goAsync()
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        scope.launch {
            try {
                val settings = settingsRepository.getSettings()
                if (!settings.autoConnectOnBoot) {
                    VoidRayLogger.d(TAG, "Auto-connect on boot is disabled")
                    return@launch
                }

                if (!serviceController.hasPermission()) {
                    VoidRayLogger.w(TAG, "Skipping auto-connect on boot: VPN permission not granted")
                    return@launch
                }

                val selectedProfile = profileRepository.getSelectedProfile()
                if (selectedProfile == null) {
                    VoidRayLogger.w(TAG, "Skipping auto-connect on boot: no selected VPN profile")
                    return@launch
                }

                VoidRayLogger.i(TAG, "Auto-connecting VPN on boot to profile '${selectedProfile.name}'")
                serviceController.connect(selectedProfile.id)
            } catch (t: Throwable) {
                VoidRayLogger.e(TAG, "Boot auto-connect failed", t)
            } finally {
                pendingResult.finish()
            }
        }
    }

    companion object {
        private const val TAG = "BootReceiver"
    }
}
