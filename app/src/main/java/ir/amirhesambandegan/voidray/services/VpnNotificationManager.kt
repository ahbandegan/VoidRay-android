package ir.amirhesambandegan.voidray.services

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import ir.amirhesambandegan.voidray.MainActivity
import ir.amirhesambandegan.voidray.R
import ir.amirhesambandegan.voidray.core.common.Constants
import ir.amirhesambandegan.voidray.core.util.FormatExtensions
import ir.amirhesambandegan.voidray.domain.model.VpnStatistics

class VpnNotificationManager(
    private val context: Context,
) {

    companion object {
        const val CHANNEL_ID = Constants.VPN_NOTIFICATION_CHANNEL_ID
        const val NOTIFICATION_ID = Constants.VPN_NOTIFICATION_ID
    }

    private val manager =
        context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

    init {
        createChannel()
    }

    private fun createChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "VPN Connection",
                NotificationManager.IMPORTANCE_LOW,
            ).apply {
                description = "VoidRay VPN tunnel status and live speed"
                setShowBadge(false)
            }
            manager.createNotificationChannel(channel)
        }
    }

    fun build(
        title: String,
        message: String,
        connected: Boolean,
        stats: VpnStatistics? = null,
    ): Notification {
        val activityIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }

        val activityPendingIntent = PendingIntent.getActivity(
            context,
            0,
            activityIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val disconnectIntent = Intent(context, VoidRayVpnService::class.java).apply {
            action = VoidRayVpnService.ACTION_DISCONNECT
        }

        val disconnectPendingIntent = PendingIntent.getService(
            context,
            1,
            disconnectIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val contentText = if (connected && stats != null) {
            "↑ ${FormatExtensions.formatSpeed(stats.uploadSpeedBytesPerSec)}  ↓ ${FormatExtensions.formatSpeed(stats.downloadSpeedBytesPerSec)}"
        } else {
            message
        }

        val subText = if (connected && stats != null) {
            "Total: ↑ ${FormatExtensions.formatBytes(stats.uploadBytes)} / ↓ ${FormatExtensions.formatBytes(stats.downloadBytes)}"
        } else {
            null
        }

        return NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_vpn_notification)
            .setContentTitle(title)
            .setContentText(contentText)
            .apply {
                if (subText != null) setSubText(subText)
            }
            .setContentIntent(activityPendingIntent)
            .setOngoing(connected)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .apply {
                if (connected) {
                    addAction(0, "Disconnect", disconnectPendingIntent)
                }
            }
            .build()
    }

    fun show(
        title: String,
        message: String,
        connected: Boolean,
        stats: VpnStatistics? = null,
    ) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS,
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) return
        }
        manager.notify(NOTIFICATION_ID, build(title, message, connected, stats))
    }

    fun cancel() {
        manager.cancel(NOTIFICATION_ID)
    }
}
