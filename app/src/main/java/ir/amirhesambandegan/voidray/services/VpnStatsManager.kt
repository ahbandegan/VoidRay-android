
package ir.amirhesambandegan.voidray.services

import ir.amirhesambandegan.voidray.engine.VpnEngine
import ir.amirhesambandegan.voidray.state.VpnStats
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

class VpnStatsManager {

    private val _stats = MutableStateFlow(VpnStats())

    val stats: StateFlow<VpnStats> = _stats.asStateFlow()

    private var pollingJob: Job? = null

    fun start(
        engine: VpnEngine,
        scope: CoroutineScope
    ) {
        stop()

        pollingJob = scope.launch {
            var previousUpload = 0L
            var previousDownload = 0L

            while (isActive && engine.isRunning()) {
                val current = engine.getStatistics()

                val uploadSpeed =
                    (current.uploadBytes - previousUpload)
                        .coerceAtLeast(0L)

                val downloadSpeed =
                    (current.downloadBytes - previousDownload)
                        .coerceAtLeast(0L)

                _stats.value = current.copy(
                    uploadSpeed = uploadSpeed,
                    downloadSpeed = downloadSpeed
                )

                previousUpload = current.uploadBytes
                previousDownload = current.downloadBytes

                delay(1000)
            }
        }
    }

    fun stop() {
        pollingJob?.cancel()
        pollingJob = null
        _stats.value = VpnStats()
    }
}
