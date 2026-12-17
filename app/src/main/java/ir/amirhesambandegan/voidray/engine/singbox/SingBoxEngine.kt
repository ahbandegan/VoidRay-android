package ir.amirhesambandegan.voidray.engine.singbox

import ir.amirhesambandegan.voidray.engine.VpnEngine
import ir.amirhesambandegan.voidray.model.VpnConfig
import ir.amirhesambandegan.voidray.state.VpnStats

class SingBoxEngine : VpnEngine {

    private var running = false
    private var stats = VpnStats()

    override suspend fun start(
        config: VpnConfig,
        tunFd: Int,
        protectSocket: (Int) -> Boolean
    ) {
        check(!running) {
            "sing-box is already running"
        }

        require(tunFd >= 0) {
            "Invalid TUN file descriptor"
        }

        // TODO:
        // 1. Initialize libbox platform interface.
        // 2. Configure the TUN descriptor.
        // 3. Register socket protection callback.
        // 4. Create and start the libbox command server.
        // 5. Forward native statistics.

        throw UnsupportedOperationException(
            "libbox native integration is not implemented yet"
        )
    }

    override suspend fun stop() {
        // TODO: Stop libbox command server and release native resources.
        running = false
    }

    override fun isRunning(): Boolean = running

    override fun getStatistics(): VpnStats = stats
}
