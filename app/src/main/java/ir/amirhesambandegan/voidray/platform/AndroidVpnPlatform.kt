package ir.amirhesambandegan.voidray.platform

import android.content.Context
import android.net.ConnectivityManager
import android.net.TrafficStats
import android.os.Build
import android.os.Process
import java.net.InetSocketAddress

/**
 * Low-level Android platform utilities for VPN traffic counters and socket owner lookup.
 */
class AndroidVpnPlatform(
    private val context: Context,
) {

    private val uid: Int = Process.myUid()

    fun getAppTxBytes(): Long {
        val value = TrafficStats.getUidTxBytes(uid)
        return if (value == TrafficStats.UNSUPPORTED.toLong()) 0L else value
    }

    fun getAppRxBytes(): Long {
        val value = TrafficStats.getUidRxBytes(uid)
        return if (value == TrafficStats.UNSUPPORTED.toLong()) 0L else value
    }

    fun findConnectionOwnerUid(
        ipProtocol: Int,
        sourceAddress: String,
        sourcePort: Int,
        destinationAddress: String,
        destinationPort: Int,
    ): Int {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
            return INVALID_UID
        }
        return runCatching {
            val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
            cm.getConnectionOwnerUid(
                ipProtocol,
                InetSocketAddress(sourceAddress, sourcePort),
                InetSocketAddress(destinationAddress, destinationPort),
            )
        }.getOrDefault(INVALID_UID)
    }

    fun getPackagesForUid(targetUid: Int): Array<String>? {
        if (targetUid < 0) return null
        return runCatching {
            context.packageManager.getPackagesForUid(targetUid)
        }.getOrNull()
    }

    companion object {
        const val INVALID_UID: Int = -1
    }
}
