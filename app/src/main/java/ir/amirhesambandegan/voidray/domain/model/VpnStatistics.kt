package ir.amirhesambandegan.voidray.domain.model

data class VpnStatistics(
    val uploadBytes: Long = 0L,
    val downloadBytes: Long = 0L,
    val uploadSpeedBytesPerSec: Long = 0L,
    val downloadSpeedBytesPerSec: Long = 0L,
    val connectionsIn: Int = 0,
    val connectionsOut: Int = 0,
    val connectedDurationMs: Long = 0L,
) {
    val totalBytes: Long
        get() = uploadBytes + downloadBytes
}
