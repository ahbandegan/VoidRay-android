package ir.amirhesambandegan.voidray.services

import android.content.Context
import android.content.Intent
import androidx.core.content.ContextCompat
import ir.amirhesambandegan.voidray.core.common.AppError
import ir.amirhesambandegan.voidray.core.common.AppResult
import ir.amirhesambandegan.voidray.core.util.VoidRayLogger

/**
 * Clean facade to prepare VPN permission and dispatch lifecycle commands to [VoidRayVpnService].
 * Note: Only profile IDs (never raw config secrets) are sent via Service Intents.
 */
class VpnServiceController(
    private val context: Context,
    private val permissionManager: VpnPermissionManager,
) {

    fun prepare(): Intent? = permissionManager.prepareVpnIntent()

    fun hasPermission(): Boolean = permissionManager.hasVpnPermission()

    fun connect(profileId: String): AppResult<Unit> {
        if (!permissionManager.hasVpnPermission()) {
            return AppResult.Failure(
                AppError.Permission("VPN permission has not been granted by the user"),
            )
        }
        if (profileId.isBlank()) {
            return AppResult.Failure(AppError.Validation("Profile ID must not be blank"))
        }

        val intent = Intent(context, VoidRayVpnService::class.java).apply {
            action = VoidRayVpnService.ACTION_CONNECT
            putExtra(VoidRayVpnService.EXTRA_PROFILE_ID, profileId)
        }
        return runCatching {
            ContextCompat.startForegroundService(context, intent)
            AppResult.Success(Unit)
        }.getOrElse { t ->
            VoidRayLogger.e(TAG, "Failed to start VoidRayVpnService", t)
            AppResult.Failure(AppError.Engine("Failed to start VPN service: ${t.message}", cause = t))
        }
    }

    fun reconnect(profileId: String? = null): AppResult<Unit> {
        if (!permissionManager.hasVpnPermission()) {
            return AppResult.Failure(AppError.Permission("VPN permission has not been granted"))
        }
        val intent = Intent(context, VoidRayVpnService::class.java).apply {
            action = VoidRayVpnService.ACTION_RECONNECT
            if (!profileId.isNullOrBlank()) {
                putExtra(VoidRayVpnService.EXTRA_PROFILE_ID, profileId)
            }
        }
        return runCatching {
            ContextCompat.startForegroundService(context, intent)
            AppResult.Success(Unit)
        }.getOrElse { t ->
            AppResult.Failure(AppError.Engine("Failed to reconnect VPN service: ${t.message}", cause = t))
        }
    }

    fun disconnect(): AppResult<Unit> {
        val intent = Intent(context, VoidRayVpnService::class.java).apply {
            action = VoidRayVpnService.ACTION_DISCONNECT
        }
        return runCatching {
            context.startService(intent)
            AppResult.Success(Unit)
        }.getOrElse { t ->
            VoidRayLogger.w(TAG, "disconnect intent dispatch failed", t)
            AppResult.Success(Unit)
        }
    }

    companion object {
        private const val TAG = "VpnServiceController"
    }
}
