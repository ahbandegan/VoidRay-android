package ir.amirhesambandegan.voidray.domain.model

data class TrafficRecord(
    val id: Long = 0L,
    val profileId: String,
    val profileName: String,
    val engineType: VpnEngineType,
    val startedAtMs: Long,
    val endedAtMs: Long,
    val uploadBytes: Long,
    val downloadBytes: Long,
) {
    val totalBytes: Long
        get() = uploadBytes + downloadBytes

    val durationMs: Long
        get() = (endedAtMs - startedAtMs).coerceAtLeast(0L)
}

data class TrafficSummary(
    val totalUploadBytes: Long = 0L,
    val totalDownloadBytes: Long = 0L,
    val sessionCount: Int = 0,
) {
    val totalBytes: Long
        get() = totalUploadBytes + totalDownloadBytes
}

data class ImportResult(
    val importedProfiles: List<ServerProfile>,
    val skippedCount: Int = 0,
    val warnings: List<String> = emptyList(),
)

data class PingResult(
    val profileId: String,
    val latencyMs: Long,
    val isReachable: Boolean,
    val errorMessage: String? = null,
)
