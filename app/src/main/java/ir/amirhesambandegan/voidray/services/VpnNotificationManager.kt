
package ir.amirhesambandegan.voidray.services

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import ir.amirhesambandegan.voidray.MainActivity
import ir.amirhesambandegan.voidray.R

class VpnNotificationManager(
    private val context: Context
) {

    companion object {
        const val CHANNEL_ID = "voidray_vpn_channel"
        const val NOTIFICATION_ID = 1001
    }

    private val manager =
        context.getSystemService(Context.NOTIFICATION_SERVICE)
                as NotificationManager

    init {
        createChannel()
    }

    private fun createChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "VPN Connection",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "VoidRay VPN connection status"
                setShowBadge(false)
            }

            manager.createNotificationChannel(channel)
        }
    }

    fun build(
        title: String,
        message: String,
        connected: Boolean
    ): Notification {

        val activityIntent = Intent(
            context,
            MainActivity::class.java
        )

        val activityPendingIntent = PendingIntent.getActivity(
            context,
            0,
            activityIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or
                    PendingIntent.FLAG_IMMUTABLE
        )

        val disconnectIntent = Intent(
            context,
            VoidRayVpnService::class.java
        ).apply {
            action = VoidRayVpnService.ACTION_DISCONNECT
        }

        val disconnectPendingIntent = PendingIntent.getService(
            context,
            1,
            disconnectIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or
                    PendingIntent.FLAG_IMMUTABLE
        )

        return NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_vpn_notification)
            .setContentTitle(title)
            .setContentText(message)
            .setContentIntent(activityPendingIntent)
            .setOngoing(connected)
            .setOnlyAlertOnce(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .apply {
                if (connected) {
                    addAction(
                        0,
                        "Disconnect",
                        disconnectPendingIntent
                    )
                }
            }
            .build()
    }

    fun show(
        title: String,
        message: String,
        connected: Boolean
    ) {
        manager.notify(
            NOTIFICATION_ID,
            build(title, message, connected)
        )
    }

    fun cancel() {
        manager.cancel(NOTIFICATION_ID)
    }
}
