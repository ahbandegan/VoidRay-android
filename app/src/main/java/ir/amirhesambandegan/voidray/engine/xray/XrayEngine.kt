
package ir.amirhesambandegan.voidray.engine.xray

import ir.amirhesambandegan.voidray.engine.VpnEngine
import ir.amirhesambandegan.voidray.model.VpnConfig
import ir.amirhesambandegan.voidray.state.VpnStats

class XrayEngine : VpnEngine {

    private var running = false
    private var stats = VpnStats()

    override suspend fun start(
        config: VpnConfig,
        tunFd: Int,
        protectSocket: (Int) -> Boolean
    ) {
        check(!running) {
            "Xray is already running"
        }

        require(tunFd >= 0) {
            "Invalid TUN file descriptor"
        }

        // TODO:
        // 1. Initialize Xray core.
        // 2. Configure the TUN-to-socks or equivalent packet path.
        // 3. Register socket protection callback.
        // 4. Start Xray.
        // 5. Forward native traffic statistics.

        throw UnsupportedOperationException(
            "Xray native integration is not implemented yet"
        )
    }

    override suspend fun stop() {
        // TODO: Stop Xray and release native resources.
        running = false
    }

    override fun isRunning(): Boolean = running

    override fun getStatistics(): VpnStats = stats
}
