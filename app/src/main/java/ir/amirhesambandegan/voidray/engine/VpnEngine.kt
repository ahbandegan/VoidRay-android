
package ir.amirhesambandegan.voidray.engine

import ir.amirhesambandegan.voidray.model.VpnConfig
import ir.amirhesambandegan.voidray.state.VpnStats

interface VpnEngine {

    suspend fun start(
        config: VpnConfig,
        tunFd: Int,
        protectSocket: (Int) -> Boolean
    )

    suspend fun stop()

    fun isRunning(): Boolean

    fun getStatistics(): VpnStats
}