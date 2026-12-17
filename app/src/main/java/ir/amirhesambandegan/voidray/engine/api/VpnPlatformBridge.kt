package ir.amirhesambandegan.voidray.engine.api

import android.content.Context
import android.net.Network

/**
 * Platform callback bridge implemented by VoidRayVpnService so native engines can create/close
 * the Android TUN interface, protect outbound sockets from VPN loops, and inspect socket owners
 * without depending directly on VpnService.
 */
interface VpnPlatformBridge {
    val appContext: Context

    /**
     * Establishes the Android TUN interface for the given configuration and returns its file descriptor.
     * Ownership of the underlying ParcelFileDescriptor remains with VpnService until [closeTun] is called.
     */
    fun openTun(config: TunConfiguration): Int

    /**
     * Closes the active TUN interface. Must only be invoked after the native engine stops using the FD.
     */
    fun closeTun()

    /**
     * Protects an outbound socket file descriptor from being routed through the VPN tunnel.
     */
    fun protectSocket(fd: Int): Boolean

    fun updateUnderlyingNetworks(networks: Array<Network>?): Boolean

    fun findConnectionOwnerUid(
        ipProtocol: Int,
        sourceAddress: String,
        sourcePort: Int,
        destinationAddress: String,
        destinationPort: Int,
    ): Int

    fun getPackagesForUid(uid: Int): Array<String>?

    fun onEngineError(message: String)

    fun onEngineStoppedUnexpectedly(reason: String?)
}
