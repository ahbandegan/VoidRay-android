package ir.amirhesambandegan.voidray.data.viewModel

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import ir.amirhesambandegan.voidray.core.common.onFailure
import ir.amirhesambandegan.voidray.core.common.onSuccess
import ir.amirhesambandegan.voidray.core.util.VoidRayLogger
import ir.amirhesambandegan.voidray.data.local.preferences.FavoriteProfilesStore
import ir.amirhesambandegan.voidray.domain.model.ServerProfile
import ir.amirhesambandegan.voidray.domain.model.Subscription
import ir.amirhesambandegan.voidray.domain.usecase.DeleteProfileUseCase
import ir.amirhesambandegan.voidray.domain.usecase.ExportProfileUseCase
import ir.amirhesambandegan.voidray.domain.usecase.GetProfilesUseCase
import ir.amirhesambandegan.voidray.domain.usecase.ImportProfileUseCase
import ir.amirhesambandegan.voidray.domain.usecase.ManageSubscriptionUseCase
import ir.amirhesambandegan.voidray.domain.usecase.SelectProfileUseCase
import ir.amirhesambandegan.voidray.domain.usecase.TestProfileLatencyUseCase
import ir.amirhesambandegan.voidray.domain.usecase.UpdateProfileUseCase
import ir.amirhesambandegan.voidray.services.VpnConfigFileImporter
import ir.amirhesambandegan.voidray.ui.components.UiFormatters
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import java.util.Locale

enum class ProfileSortMode(val label: String) {
    DEFAULT("Default"),
    FASTEST_PING("Fastest Ping"),
}

data class ProfilesUiState(
    val profiles: List<ServerProfile> = emptyList(),
    val noticeProfiles: List<ServerProfile> = emptyList(),
    val totalConnectableCount: Int = 0,
    val totalProfileCount: Int = 0,
    val subscriptions: List<Subscription> = emptyList(),
    val selectedSubscriptionId: String? = null,
    val sortMode: ProfileSortMode = ProfileSortMode.DEFAULT,
    val favoriteIds: Set<String> = emptySet(),
    val searchQuery: String = "",
    val isBusy: Boolean = false,
    val isTestingAll: Boolean = false,
    val testingProfileIds: Set<String> = emptySet(),
    val refreshingSubscriptionIds: Set<String> = emptySet(),
)

class ProfilesViewModel(
    getProfiles: GetProfilesUseCase,
    private val selectProfileUseCase: SelectProfileUseCase,
    private val importProfileUseCase: ImportProfileUseCase,
    private val fileImporter: VpnConfigFileImporter,
    private val updateProfileUseCase: UpdateProfileUseCase,
    private val deleteProfileUseCase: DeleteProfileUseCase,
    private val exportProfileUseCase: ExportProfileUseCase,
    private val testLatencyUseCase: TestProfileLatencyUseCase,
    private val subscriptionUseCase: ManageSubscriptionUseCase,
    private val favoritesStore: FavoriteProfilesStore,
) : ViewModel() {

    private val _searchQuery = MutableStateFlow("")
    private val _selectedSubscriptionId = MutableStateFlow<String?>(null)
    private val _sortMode = MutableStateFlow(ProfileSortMode.DEFAULT)
    private val _isBusy = MutableStateFlow(false)
    private val _isTestingAll = MutableStateFlow(false)
    private val _testingProfileIds = MutableStateFlow<Set<String>>(emptySet())
    private val _refreshingSubscriptionIds = MutableStateFlow<Set<String>>(emptySet())

    private val _message = MutableSharedFlow<String>(extraBufferCapacity = 4)
    val message: SharedFlow<String> = _message.asSharedFlow()

    private val _exportedConfig = MutableSharedFlow<Pair<String, String>>(extraBufferCapacity = 2)
    val exportedConfig: SharedFlow<Pair<String, String>> = _exportedConfig.asSharedFlow()

    private var hasAutoUpdatedSubs = false

    val uiState: StateFlow<ProfilesUiState> = combine(
        combine(
            getProfiles.observeAll(),
            subscriptionUseCase.observeAll(),
            favoritesStore.favoriteIds,
            _searchQuery,
        ) { profiles, subs, favIds, query ->
            BaseProfilesSnapshot(profiles, subs, favIds, query)
        },
        _selectedSubscriptionId,
        _sortMode,
        combine(
            _isBusy,
            _isTestingAll,
            _testingProfileIds,
            _refreshingSubscriptionIds,
        ) { busy, testingAll, testingIds, refreshingIds ->
            BusySnapshot(busy, testingAll, testingIds, refreshingIds)
        },
    ) { base, selectedSubId, sortMode, busy ->
        val effectiveSubId = selectedSubId?.takeIf { id ->
            id == MANUAL_FILTER_ID || base.subscriptions.any { it.id == id }
        }

        val scopedBySub = when (effectiveSubId) {
            null -> base.profiles
            MANUAL_FILTER_ID -> base.profiles.filter { it.subscriptionId == null }
            else -> base.profiles.filter { it.subscriptionId == effectiveSubId }
        }

        val [notices, connectable] = scopedBySub.partition { UiFormatters.isInfoNoticeProfile(it) }
        val normalizedQuery = UiFormatters.normalizeForMatch(base.searchQuery.trim())

        val filtered = if (normalizedQuery.isEmpty()) {
            connectable
        } else {
            connectable.filter { p ->
                UiFormatters.normalizeForMatch(p.name).contains(normalizedQuery) ||
                        p.serverAddress.lowercase(Locale.US).contains(normalizedQuery) ||
                        p.protocol.displayName.lowercase(Locale.US).contains(normalizedQuery)
            }
        }

        val sorted = when (sortMode) {
            ProfileSortMode.DEFAULT -> filtered.sortedByDescending { it.id in base.favoriteIds }
            ProfileSortMode.FASTEST_PING -> filtered.sortedWith(
                compareByDescending<ServerProfile> { it.id in base.favoriteIds }
                    .thenBy { latencySortKey(it.latencyMs) },
            )
        }

        ProfilesUiState(
            profiles = sorted,
            noticeProfiles = notices,
            totalConnectableCount = connectable.size,
            totalProfileCount = base.profiles.size,
            subscriptions = base.subscriptions,
            selectedSubscriptionId = effectiveSubId,
            sortMode = sortMode,
            favoriteIds = base.favoriteIds,
            searchQuery = base.searchQuery,
            isBusy = busy.isBusy,
            isTestingAll = busy.isTestingAll,
            testingProfileIds = busy.testingProfileIds,
            refreshingSubscriptionIds = busy.refreshingSubscriptionIds,
        )
    }.onEach { state ->
        if (!hasAutoUpdatedSubs && state.profiles.isNotEmpty() && state.subscriptions.isNotEmpty()) {
            hasAutoUpdatedSubs = true
            updateProfiles(
                subscriptions = state.subscriptions,
                maxConcurrency = 2,
                silent = true,
            )
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), ProfilesUiState())

    fun onSearchQueryChange(query: String) {
        _searchQuery.value = query
    }

    fun selectSubscriptionFilter(subscriptionId: String?) {
        _selectedSubscriptionId.value = subscriptionId
    }

    fun toggleSortMode() {
        _sortMode.value = when (_sortMode.value) {
            ProfileSortMode.DEFAULT -> ProfileSortMode.FASTEST_PING
            ProfileSortMode.FASTEST_PING -> ProfileSortMode.DEFAULT
        }
    }

    fun selectProfile(profileId: String) {
        viewModelScope.launch {
            selectProfileUseCase(profileId = profileId, reconnectIfConnected = true)
                .onFailure { error -> _message.emit(error.message) }
        }
    }

    fun toggleFavorite(profileId: String) {
        viewModelScope.launch {
            favoritesStore.toggleFavorite(profileId)
        }
    }

    fun pingProfile(profileId: String) {
        if (profileId in _testingProfileIds.value) return
        viewModelScope.launch {
            _testingProfileIds.update { it + profileId }
            testLatencyUseCase.testSingle(profileId)
                .onFailure { error -> _message.emit(error.message) }
            _testingProfileIds.update { it - profileId }
        }
    }

    fun pingAllProfiles() {
        if (_isTestingAll.value) return
        viewModelScope.launch {
            _isTestingAll.value = true
            testLatencyUseCase.testAll()
                .onSuccess { results ->
                    val reachable = results.count { it.isReachable }
                    _message.emit("Ping complete: $reachable/${results.size} reachable")
                }
                .onFailure { error ->
                    _message.emit(error.message)
                }
            _isTestingAll.value = false
        }
    }

    /**
     * Smart import used by both 1-tap Clipboard import and the Import URL dialog.
     * Automatically detects remote subscription URLs (`http://` / `https://`) vs.
     * direct share links (`vless://`, `vmess://`, `trojan://`, `ss://`, etc.), Base64 lists, or raw JSON.
     */
    fun importSmart(rawText: String, fallbackName: String? = null) {
        val trimmed = rawText.trim()
        if (trimmed.isEmpty()) {
            viewModelScope.launch { _message.emit("Clipboard or input is empty") }
            return
        }

        if (isLikelySubscriptionUrl(trimmed)) {
            val inferredName = fallbackName?.takeIf { it.isNotBlank() }
                ?: inferSubscriptionNameFromUrl(trimmed)
            addSubscription(name = inferredName, url = trimmed, autoUpdate = true)
            return
        }

        importFromText(trimmed, fallbackName)
    }

    fun importFromText(rawText: String, fallbackName: String? = null) {
        val trimmed = rawText.trim()
        if (trimmed.isEmpty()) {
            viewModelScope.launch { _message.emit("Paste a valid share link or JSON config first") }
            return
        }
        viewModelScope.launch {
            _isBusy.value = true
            importProfileUseCase(trimmed, fallbackName?.takeIf { it.isNotBlank() })
                .onSuccess { result ->
                    val count = result.importedProfiles.size
                    val label = if (count == 1) "1 profile imported" else "$count profiles imported"
                    VoidRayLogger.i(TAG, "Imported $count profile(s) from text")
                    _message.emit(label)
                }
                .onFailure { error ->
                    VoidRayLogger.w(TAG, "Import from text failed: ${error.message}")
                    _message.emit(error.message)
                }
            _isBusy.value = false
        }
    }

    fun importFromUri(uri: Uri) {
        viewModelScope.launch {
            _isBusy.value = true
            fileImporter.importFromUri(uri)
                .onSuccess { result ->
                    val count = result.importedProfiles.size
                    val label =
                        if (count == 1) "1 profile imported from file" else "$count profiles imported from file"
                    _message.emit(label)
                }
                .onFailure { error ->
                    _message.emit(error.message)
                }
            _isBusy.value = false
        }
    }

    fun updateProfile(profile: ServerProfile) {
        viewModelScope.launch {
            updateProfileUseCase(profile)
                .onSuccess { _message.emit("Profile updated") }
                .onFailure { error -> _message.emit(error.message) }
        }
    }

    fun updateProfiles(
        subscriptions: List<Subscription>,
        maxConcurrency: Int = 2,
        silent: Boolean = false,
    ) {
        val targetIds = subscriptions
            .asSequence()
            .map { it.id }
            .distinct()
            .filterNot { it in _refreshingSubscriptionIds.value }
            .toList()

        if (targetIds.isEmpty()) return

        viewModelScope.launch {
            _refreshingSubscriptionIds.update { it + targetIds }

            var successCount = 0
            var totalProfiles = 0
            val semaphore = Semaphore(maxConcurrency.coerceAtLeast(1))

            coroutineScope {
                targetIds.map { subId ->
                    async {
                        semaphore.withPermit {
                            try {
                                subscriptionUseCase.refresh(subId)
                                    .onSuccess { result ->
                                        successCount++
                                        totalProfiles += result.importedProfiles.size
                                    }
                                    .onFailure { error ->
                                        VoidRayLogger.w(TAG, "Subscription '$subId' refresh failed: ${error.message}")
                                    }
                            } finally {
                                _refreshingSubscriptionIds.update { it - subId }
                            }
                        }
                    }
                }.awaitAll()
            }

            val failedCount = targetIds.size - successCount
            val summary = when {
                failedCount == 0 -> "Updated $successCount subscription(s) ($totalProfiles profiles)"
                successCount == 0 -> "Failed to update ${targetIds.size} subscription(s)"
                else -> "Updated $successCount/${targetIds.size} subscriptions ($totalProfiles profiles)"
            }

            VoidRayLogger.i(TAG, summary)
            if (!silent) {
                _message.emit(summary)
            }
        }
    }

    fun deleteProfile(profileId: String) {
        viewModelScope.launch {
            deleteProfileUseCase(profileId)
                .onSuccess {
                    favoritesStore.removeFavorite(profileId)
                    _message.emit("Profile deleted")
                }
                .onFailure { error -> _message.emit(error.message) }
        }
    }

    fun exportProfile(profile: ServerProfile) {
        viewModelScope.launch {
            exportProfileUseCase(profile.id)
                .onSuccess { exported ->
                    _exportedConfig.emit(profile.name to exported)
                }
                .onFailure { error ->
                    _message.emit(error.message)
                }
        }
    }

    fun addSubscription(name: String, url: String, autoUpdate: Boolean) {
        val cleanName = name.trim()
        val cleanUrl = url.trim()
        if (cleanUrl.isEmpty()) {
            viewModelScope.launch { _message.emit("Subscription URL is required") }
            return
        }
        viewModelScope.launch {
            _isBusy.value = true
            subscriptionUseCase.addAndRefresh(
                name = cleanName.ifBlank { "Subscription" },
                url = cleanUrl,
                autoUpdate = autoUpdate,
            )
                .onSuccess { sub ->
                    if (sub.profileCount > 0) {
                        VoidRayLogger.i(
                            TAG,
                            "Subscription '${sub.name}' synced ${sub.profileCount} profile(s)"
                        )
                        _message.emit("Subscription '${sub.name}' synced (${sub.profileCount} profiles)")
                    } else {
                        subscriptionUseCase.refresh(sub.id)
                            .onSuccess { result ->
                                VoidRayLogger.i(
                                    TAG,
                                    "Subscription '${sub.name}' synced ${result.importedProfiles.size} profile(s)"
                                )
                                _message.emit("Subscription '${sub.name}' synced (${result.importedProfiles.size} profiles)")
                            }
                            .onFailure { refreshError ->
                                VoidRayLogger.w(
                                    TAG,
                                    "Subscription '${sub.name}' refresh failed: ${refreshError.message}"
                                )
                                _message.emit("Saved subscription, sync failed: ${refreshError.message}")
                            }
                    }
                }
                .onFailure { error ->
                    VoidRayLogger.w(TAG, "Add subscription failed: ${error.message}")
                    _message.emit(error.message)
                }
            _isBusy.value = false
        }
    }

    fun refreshSubscription(subscriptionId: String) {
        if (subscriptionId in _refreshingSubscriptionIds.value) return
        viewModelScope.launch {
            _refreshingSubscriptionIds.update { it + subscriptionId }
            subscriptionUseCase.refresh(subscriptionId)
                .onSuccess { result ->
                    VoidRayLogger.i(
                        TAG,
                        "Refreshed subscription: ${result.importedProfiles.size} profile(s)"
                    )
                    _message.emit("Synced ${result.importedProfiles.size} profiles")
                }
                .onFailure { error ->
                    VoidRayLogger.w(TAG, "Subscription refresh failed: ${error.message}")
                    _message.emit(error.message)
                }
            _refreshingSubscriptionIds.update { it - subscriptionId }
        }
    }

    fun deleteSubscription(subscriptionId: String, deleteProfiles: Boolean = true) {
        viewModelScope.launch {
            subscriptionUseCase.delete(subscriptionId, deleteProfiles)
                .onSuccess { _message.emit("Subscription removed") }
                .onFailure { error -> _message.emit(error.message) }
        }
    }

    private fun latencySortKey(latencyMs: Long?): Long = when {
        latencyMs == null -> Long.MAX_VALUE - 1L
        latencyMs < 0L -> Long.MAX_VALUE
        else -> latencyMs
    }

    private fun isLikelySubscriptionUrl(text: String): Boolean {
        if ('\n' in text || '\r' in text || ' ' in text) return false
        val lower = text.lowercase(Locale.US)
        if (!lower.startsWith("https://") && !lower.startsWith("http://")) return false
        val parsed = runCatching { java.net.URI(text) }.getOrNull() ?: return false
        val hasUserInfo = !parsed.rawUserInfo.isNullOrBlank()
        val hasPath = !parsed.rawPath.isNullOrBlank() && parsed.rawPath != "/"
        val hasQuery = !parsed.rawQuery.isNullOrBlank()
        return !(lower.startsWith("http://") && hasUserInfo && !hasPath && !hasQuery) && !parsed.host.isNullOrBlank()
    }

    private fun inferSubscriptionNameFromUrl(url: String): String {
        val parsed = runCatching { java.net.URI(url) }.getOrNull()
        val fragment = parsed?.fragment?.trim()?.takeIf { it.isNotEmpty() }
        if (fragment != null) return fragment
        return "Subscription"
    }

    private data class BaseProfilesSnapshot(
        val profiles: List<ServerProfile>,
        val subscriptions: List<Subscription>,
        val favoriteIds: Set<String>,
        val searchQuery: String,
    )

    private data class BusySnapshot(
        val isBusy: Boolean,
        val isTestingAll: Boolean,
        val testingProfileIds: Set<String>,
        val refreshingSubscriptionIds: Set<String>,
    )

    companion object {
        const val MANUAL_FILTER_ID = "__manual__"
        private const val TAG = "ProfilesViewModel"
    }
}
