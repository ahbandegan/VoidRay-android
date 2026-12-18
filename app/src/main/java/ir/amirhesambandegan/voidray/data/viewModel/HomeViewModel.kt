package ir.amirhesambandegan.voidray.data.viewModel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import ir.amirhesambandegan.voidray.core.common.onFailure
import ir.amirhesambandegan.voidray.domain.model.ServerProfile
import ir.amirhesambandegan.voidray.domain.model.VpnConnectionState
import ir.amirhesambandegan.voidray.domain.model.VpnStatistics
import ir.amirhesambandegan.voidray.domain.usecase.ConnectVpnUseCase
import ir.amirhesambandegan.voidray.domain.usecase.DisconnectVpnUseCase
import ir.amirhesambandegan.voidray.domain.usecase.GetProfilesUseCase
import ir.amirhesambandegan.voidray.domain.usecase.GetTrafficHistoryUseCase
import ir.amirhesambandegan.voidray.domain.usecase.ObserveVpnStateUseCase
import ir.amirhesambandegan.voidray.domain.usecase.ObserveVpnStatisticsUseCase
import ir.amirhesambandegan.voidray.domain.usecase.ToggleVpnUseCase
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.util.Calendar

class HomeViewModel(
    observeVpnState: ObserveVpnStateUseCase,
    observeVpnStatistics: ObserveVpnStatisticsUseCase,
    getProfiles: GetProfilesUseCase,
    getTrafficHistory: GetTrafficHistoryUseCase,
    private val connectVpn: ConnectVpnUseCase,
    private val disconnectVpn: DisconnectVpnUseCase,
    private val toggleVpn: ToggleVpnUseCase,
) : ViewModel() {

    val vpnState: StateFlow<VpnConnectionState> = observeVpnState()
    val stats: StateFlow<VpnStatistics> = observeVpnStatistics()

    val selectedProfile: StateFlow<ServerProfile?> = getProfiles.observeSelected()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    val allProfilesCount: StateFlow<Int> = getProfiles.observeAll()
        .combine(selectedProfile) { profiles, _ -> profiles.size }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 0)

    val todayTrafficBytes: StateFlow<Long> = combine(
        getTrafficHistory.observeSummarySince(startOfTodayMillis()),
        stats,
    ) { recordedToday, liveStats ->
        recordedToday.totalBytes + liveStats.totalBytes
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 0L)

    private val _errorMessage = MutableSharedFlow<String>(extraBufferCapacity = 4)
    val errorMessage: SharedFlow<String> = _errorMessage.asSharedFlow()

    fun connect(profileId: String? = null) {
        viewModelScope.launch {
            connectVpn(profileId).onFailure { error ->
                _errorMessage.emit(error.message)
            }
        }
    }

    fun disconnect() {
        viewModelScope.launch {
            disconnectVpn().onFailure { error ->
                _errorMessage.emit(error.message)
            }
        }
    }

    fun toggle(profileId: String? = null) {
        viewModelScope.launch {
            toggleVpn(profileId).onFailure { error ->
                _errorMessage.emit(error.message)
            }
        }
    }

    private fun startOfTodayMillis(): Long {
        val cal = Calendar.getInstance()
        cal.set(Calendar.HOUR_OF_DAY, 0)
        cal.set(Calendar.MINUTE, 0)
        cal.set(Calendar.SECOND, 0)
        cal.set(Calendar.MILLISECOND, 0)
        return cal.timeInMillis
    }
}
