package ir.amirhesambandegan.voidray.services

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.VpnService
import android.os.Build
import androidx.core.content.ContextCompat

/**
 * Checks VPN consent (`VpnService.prepare`) and runtime notification permission (Android 13+).
 */
class VpnPermissionManager(
    private val context: Context,
) {

    /**
     * Returns an Intent to launch via Activity Result API if VPN consent is required,
     * or `null` if permission has already been granted.
     */
    fun prepareVpnIntent(): Intent? = VpnService.prepare(context)

    fun hasVpnPermission(): Boolean = VpnService.prepare(context) == null

    fun hasNotificationPermission(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS,
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }

    fun requiredNotificationPermissionOrNull(): String? {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !hasNotificationPermission()) {
            Manifest.permission.POST_NOTIFICATIONS
        } else {
            null
        }
    }
}
