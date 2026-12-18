package ir.amirhesambandegan.voidray.data.viewModel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import ir.amirhesambandegan.voidray.domain.model.TrafficRecord
import ir.amirhesambandegan.voidray.domain.model.VpnConnectionState
import ir.amirhesambandegan.voidray.domain.model.VpnStatistics
import ir.amirhesambandegan.voidray.domain.usecase.GetTrafficHistoryUseCase
import ir.amirhesambandegan.voidray.domain.usecase.ObserveVpnStateUseCase
import ir.amirhesambandegan.voidray.domain.usecase.ObserveVpnStatisticsUseCase
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

enum class StatsTimeRange(val chipLabel: String, val subtitleLabel: String, val days: Int?) {
    SEVEN_DAYS("7 Days", "Past 7 days", 7),
    THIRTY_DAYS("30 Days", "Past 30 days", 30),
    ALL_TIME("All Time", "All recorded sessions", null),
}

data class DailyTrafficBar(
    val dayLabel: String,
    val downloadBytes: Long,
    val uploadBytes: Long,
    val isToday: Boolean,
)

data class StatisticsUiState(
    val range: StatsTimeRange = StatsTimeRange.SEVEN_DAYS,
    val totalDownloadBytes: Long = 0L,
    val totalUploadBytes: Long = 0L,
    val combinedBytes: Long = 0L,
    val periodDurationMs: Long = 0L,
    val dailyBars: List<DailyTrafficBar> = emptyList(),
    val recentSessions: List<TrafficRecord> = emptyList(),
)

class StatisticsViewModel(
    observeVpnState: ObserveVpnStateUseCase,
    observeVpnStatistics: ObserveVpnStatisticsUseCase,
    private val trafficHistoryUseCase: GetTrafficHistoryUseCase,
) : ViewModel() {

    val vpnState: StateFlow<VpnConnectionState> = observeVpnState()
    val liveStats: StateFlow<VpnStatistics> = observeVpnStatistics()

    private val _selectedRange = MutableStateFlow(StatsTimeRange.SEVEN_DAYS)
    val selectedRange: StateFlow<StatsTimeRange> = _selectedRange.asStateFlow()

    val uiState: StateFlow<StatisticsUiState> = combine(
        trafficHistoryUseCase.observeSessions(limit = 200),
        liveStats,
        _selectedRange,
    ) { sessions, live, range ->
        val now = System.currentTimeMillis()
        val cutoffMs = range.days?.let { days ->
            startOfDaysAgoMillis(days - 1, now)
        } ?: 0L

        val filteredSessions = if (cutoffMs > 0L) {
            sessions.filter { it.endedAtMs >= cutoffMs }
        } else {
            sessions
        }

        val recordedDown = filteredSessions.sumOf { it.downloadBytes }
        val recordedUp = filteredSessions.sumOf { it.uploadBytes }
        val recordedDuration = filteredSessions.sumOf { it.durationMs }

        val totalDown = recordedDown + live.downloadBytes
        val totalUp = recordedUp + live.uploadBytes
        val totalDuration = recordedDuration + live.connectedDurationMs

        StatisticsUiState(
            range = range,
            totalDownloadBytes = totalDown,
            totalUploadBytes = totalUp,
            combinedBytes = totalDown + totalUp,
            periodDurationMs = totalDuration,
            dailyBars = buildSevenDayBars(sessions, live, now),
            recentSessions = filteredSessions.take(10),
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), StatisticsUiState())

    fun cycleRange() {
        val entries = StatsTimeRange.entries
        val nextIdx = (entries.indexOf(_selectedRange.value) + 1) % entries.size
        _selectedRange.value = entries[nextIdx]
    }

    fun clearHistory() {
        viewModelScope.launch {
            trafficHistoryUseCase.clearHistory()
        }
    }

    private fun buildSevenDayBars(
        sessions: List<TrafficRecord>,
        live: VpnStatistics,
        nowMs: Long,
    ): List<DailyTrafficBar> {
        val dayFormat = SimpleDateFormat("EEE", Locale.US)
        val bars = ArrayList<DailyTrafficBar>(7)
        for (daysAgo in 6 downTo 0) {
            val dayStart = startOfDaysAgoMillis(daysAgo, nowMs)
            val dayEnd = dayStart + DAY_MILLIS
            val isToday = daysAgo == 0

            val daySessions = sessions.filter { it.endedAtMs in dayStart until dayEnd }
            val down = daySessions.sumOf { it.downloadBytes } + if (isToday) live.downloadBytes else 0L
            val up = daySessions.sumOf { it.uploadBytes } + if (isToday) live.uploadBytes else 0L

            bars.add(
                DailyTrafficBar(
                    dayLabel = dayFormat.format(Date(dayStart)),
                    downloadBytes = down,
                    uploadBytes = up,
                    isToday = isToday,
                ),
            )
        }
        return bars
    }

    private fun startOfDaysAgoMillis(daysAgo: Int, nowMs: Long): Long {
        val cal = Calendar.getInstance()
        cal.timeInMillis = nowMs
        cal.set(Calendar.HOUR_OF_DAY, 0)
        cal.set(Calendar.MINUTE, 0)
        cal.set(Calendar.SECOND, 0)
        cal.set(Calendar.MILLISECOND, 0)
        cal.add(Calendar.DAY_OF_YEAR, -daysAgo)
        return cal.timeInMillis
    }

    private companion object {
        const val DAY_MILLIS = 24L * 60L * 60L * 1000L
    }
}
