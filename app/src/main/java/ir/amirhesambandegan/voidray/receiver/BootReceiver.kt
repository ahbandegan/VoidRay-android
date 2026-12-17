
package ir.amirhesambandegan.voidray.receiver

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

class BootReceiver : BroadcastReceiver() {

    override fun onReceive(
        context: Context,
        intent: Intent
    ) {

        if (intent.action != Intent.ACTION_BOOT_COMPLETED) {
            return
        }

        // TODO:
        // Check auto-connect preference.
        // Load the saved VPN profile.
        // Notify the user or schedule a permitted reconnect flow.
    }
}
