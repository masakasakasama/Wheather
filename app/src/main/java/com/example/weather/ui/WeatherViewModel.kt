package com.example.weather.ui

import android.app.Application
import android.content.Intent
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.weather.AppServices
import com.example.weather.BuildConfig
import com.example.weather.data.model.NotificationSettings
import com.example.weather.data.model.PresetLocations
import com.example.weather.data.model.WeatherLocation
import com.example.weather.data.model.WeatherSnapshot
import com.example.weather.data.model.isDeviceLocation
import com.example.weather.data.model.sameForecastPlaceAs
import com.example.weather.location.DeviceFix
import com.example.weather.location.LocationProvider
import com.example.weather.location.RefreshTarget
import com.example.weather.location.foregroundTargets
import com.example.weather.location.pollForegroundRadar
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

private const val MAX_RECENT_SNAPSHOTS = 12

internal class WeatherViewModel(application: Application) : AndroidViewModel(application) {
    private val repository = AppServices.repository
    private val locationProvider = LocationProvider(application)
    private val _uiState = MutableStateFlow(WeatherUiState())
    val uiState: StateFlow<WeatherUiState> = _uiState.asStateFlow()
    private var locationSearchJob: Job? = null
    private var locationSearchSequence = 0
    private var weatherRefreshJob: Job? = null
    private var weatherRefreshSequence = 0
    private var foregroundRefreshJob: Job? = null
    private var radarRefreshJob: Job? = null
    private var regionalForecastJob: Job? = null
    private var visible = false

    private val recentSnapshots = RecentSnapshots(MAX_RECENT_SNAPSHOTS)

    init {
        viewModelScope.launch {
            combine(
                repository.weather,
                repository.selectedLocation,
                repository.savedLocations,
                repository.notificationSettings,
            ) { weather, location, savedLocations, notificationSettings ->
                WeatherStateBundle(weather, location, savedLocations, notificationSettings)
            }.collect { bundle ->
                val current = bundle.weather?.takeIf { it.location.sameForecastPlaceAs(bundle.location) }
                current?.let(recentSnapshots::remember)
                // Swiping back to a place shows its last forecast at once (header says how
                // old it is) while the refresh for that place runs.
                val shown = current ?: recentSnapshots.latestFor(bundle.location)
                _uiState.update {
                    it.copy(
                        snapshot = shown,
                        selectedLocation = bundle.location,
                        selectionLoaded = true,
                        savedLocations = bundle.savedLocations,
                        notificationSettings = bundle.notificationSettings,
                    )
                }
            }
        }
    }

    fun needsPermissionPrompt(): Boolean = !locationProvider.hasLocationPermission()

    suspend fun shouldPromptOnLaunch(): Boolean =
        needsPermissionPrompt() && repository.storedLocationOnce()?.isDeviceLocation() != false

    fun refreshUsingDeviceLocation() = scheduleRefresh(requestDevice = true)

    fun refreshSelected() {
        scheduleRefresh()
        if (visible) {
            startRadarRefresh()
            startRegionalForecastRefresh()
        }
    }

    fun startForegroundRefresh() {
        if (visible) return
        visible = true
        scheduleRefresh()
        startRadarRefresh()
        startRegionalForecastRefresh()
    }

    fun stopForegroundRefresh() {
        visible = false
        foregroundRefreshJob?.cancel()
        foregroundRefreshJob = null
        radarRefreshJob?.cancel()
        radarRefreshJob = null
        regionalForecastJob?.cancel()
        regionalForecastJob = null
        _uiState.update { it.copy(verifiedLocation = null, isLocating = false) }
    }

    private fun startRegionalForecastRefresh() {
        regionalForecastJob?.cancel()
        regionalForecastJob = viewModelScope.launch {
            // Same verified foreground location as radar, but an independent source and timer.
            uiState.map { it.regionalForecastTarget() }.distinctUntilChanged().collectLatest { location ->
                if (location == null) return@collectLatest
                while (true) {
                    val reading = AppServices.regionalForecastClient.fetch(location)
                    _uiState.update {
                        if (it.regionalForecastTarget() == location) it.copy(regionalForecast = reading) else it
                    }
                    delay(30 * 60_000L)
                }
            }
        }
    }

    private fun startRadarRefresh() {
        radarRefreshJob?.cancel()
        radarRefreshJob = viewModelScope.launch {
            uiState.map { it.radarTarget() }.distinctUntilChanged().collectLatest { location ->
                if (location == null) return@collectLatest
                pollForegroundRadar(
                    location = location,
                    previous = uiState.value.liveRadar,
                    observe = { AppServices.rainRadars.at(it)?.latestObservation(it) },
                    publish = { reading ->
                        _uiState.update {
                            if (it.radarTarget() == reading.location) it.copy(liveRadar = reading) else it
                        }
                    },
                )
            }
        }
    }

    private fun scheduleRefresh(
        requestDevice: Boolean = false,
        changeSelection: suspend () -> Unit = {},
    ) {
        if (!visible) return
        // Cancel the previous timer and any pending fix *before* switching to a pinned city.
        foregroundRefreshJob?.cancel()
        foregroundRefreshJob = viewModelScope.launch {
            changeSelection()
            foregroundTargets(
                requestDevice, repository::storedLocationOnce, locationProvider::current,
            ).collect { target ->
                when (target) {
                    RefreshTarget.Locating -> showLocating()
                    is RefreshTarget.Current -> useDeviceFix(target.fix)
                    is RefreshTarget.Unavailable -> fallBackFromDevice(target.previous)
                    is RefreshTarget.Pinned -> showPinned(target.location)
                }
            }
        }
    }

    private fun showLocating() {
        _uiState.update { it.copy(isLocating = true, verifiedLocation = null, errorMessage = null) }
    }

    private suspend fun useDeviceFix(fix: DeviceFix) {
        repository.saveLocation(fix.location)
        _uiState.update {
            it.copy(isLocating = false, verifiedLocation = fix.location, approximate = fix.approximate)
        }
        refresh(fix.location)
    }

    private suspend fun fallBackFromDevice(previous: WeatherLocation?) {
        // Never overwrite saved coordinates or refresh an old device fix as if it were new.
        if (previous == null) refresh(PresetLocations.first())
        val message = locationUnavailableMessage(needsPermissionPrompt(), previous)
        _uiState.update { it.copy(isLocating = false, errorMessage = message) }
        if (previous?.isDeviceLocation() == true) repository.locationUnavailable(previous)
    }

    private fun showPinned(location: WeatherLocation) {
        _uiState.update { it.copy(isLocating = false, verifiedLocation = null) }
        refresh(location)
    }

    fun selectLocation(location: WeatherLocation) {
        scheduleRefresh {
            repository.saveLocation(location)
            _uiState.update { it.copy(searchResults = emptyList(), locationSearchMessage = null) }
        }
    }

    fun moveLocation(location: WeatherLocation, direction: Int) {
        viewModelScope.launch {
            repository.moveLocation(location, direction)
        }
    }

    fun deleteLocation(location: WeatherLocation) {
        scheduleRefresh { repository.deleteLocation(location) }
    }

    fun updateNotificationSettings(settings: NotificationSettings) {
        viewModelScope.launch {
            repository.saveNotificationSettings(settings)
        }
    }

    fun searchLocations(query: String) {
        val normalized = query.trim()
        locationSearchJob?.cancel()
        val sequence = ++locationSearchSequence
        if (normalized.length < 2) {
            _uiState.update {
                it.copy(
                    searchResults = emptyList(),
                    isSearchingLocation = false,
                    locationSearchMessage = "都市名を2文字以上入力してください",
                )
            }
            return
        }
        locationSearchJob = viewModelScope.launch {
            _uiState.update {
                it.copy(
                    searchResults = emptyList(),
                    isSearchingLocation = true,
                    locationSearchMessage = null,
                )
            }
            repository.searchLocations(normalized)
                .onSuccess { result ->
                    if (sequence != locationSearchSequence) return@onSuccess
                    val results = result.locations
                    _uiState.update {
                        it.copy(
                            searchResults = results,
                            isSearchingLocation = false,
                            locationSearchMessage =
                                locationSearchResultMessage(normalized, results.size, result.isSuggestion),
                        )
                    }
                }
                .onFailure {
                    if (sequence != locationSearchSequence) return@onFailure
                    _uiState.update {
                        it.copy(
                            searchResults = emptyList(),
                            isSearchingLocation = false,
                            locationSearchMessage = "検索できませんでした。通信状態を確認して再試行してください",
                        )
                    }
                }
        }
    }

    fun dismissError() {
        _uiState.update { it.copy(errorMessage = null) }
    }

    fun dismissUpdate() {
        _uiState.update { it.copy(updateInfo = null) }
    }

    fun checkForUpdate(manual: Boolean = false) {
        viewModelScope.launch {
            _uiState.update { it.copy(isCheckingUpdate = true, updateCheckMessage = null) }
            AppServices.updateClient.checkForUpdate(BuildConfig.VERSION_CODE)
                .onSuccess { info ->
                    _uiState.update {
                        it.copy(
                            updateInfo = info,
                            isCheckingUpdate = false,
                            updateCheckMessage = when {
                                info != null -> null
                                manual -> "お使いのバージョンが最新です"
                                else -> null
                            },
                        )
                    }
                }
                .onFailure {
                    _uiState.update {
                        it.copy(
                            isCheckingUpdate = false,
                            updateCheckMessage = if (manual) "アップデートを確認できませんでした" else null,
                        )
                    }
                }
        }
    }

    fun dismissUpdateCheckMessage() {
        _uiState.update { it.copy(updateCheckMessage = null) }
    }

    fun installUpdate() {
        val info = uiState.value.updateInfo ?: return
        viewModelScope.launch {
            _uiState.update { it.copy(isDownloadingUpdate = true) }
            runCatching { AppServices.updateInstaller.downloadAndOpenInstaller(info) }
                .onFailure { error ->
                    _uiState.update {
                        it.copy(errorMessage = error.message ?: "更新APKを開けませんでした。")
                    }
                }
            _uiState.update { it.copy(isDownloadingUpdate = false) }
        }
    }

    fun openUpdateInBrowser() {
        val info = uiState.value.updateInfo ?: return
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(info.apkUrl))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        getApplication<Application>().startActivity(intent)
    }

    private fun refresh(location: WeatherLocation) {
        weatherRefreshJob?.cancel()
        val sequence = ++weatherRefreshSequence
        // Not inside launch: started from another coroutine it may run later and wipe the caller's own message.
        _uiState.update { it.copy(isRefreshing = true, errorMessage = null) }
        weatherRefreshJob = viewModelScope.launch {
            // Even with a pinned city open, a CURRENT widget can acquire a fresh foreground fix.
            launch { repository.refreshWidgets(refreshing = location) }
            repository.refresh(location)
                .onFailure { error ->
                    if (sequence != weatherRefreshSequence) return@onFailure
                    _uiState.update {
                        it.copy(errorMessage = refreshFailureMessage(it.snapshot != null, error.message))
                    }
                }
            if (sequence != weatherRefreshSequence) return@launch
            refreshDisaster(location)
            _uiState.update { it.copy(isRefreshing = false) }
        }
    }

    private suspend fun refreshDisaster(location: WeatherLocation) {
        AppServices.disasterClient.fetchSummary(location)
            .onSuccess { summary ->
                _uiState.update { it.copy(disasterSummary = summary) }
            }
    }
}

private data class WeatherStateBundle(
    val weather: WeatherSnapshot?,
    val location: WeatherLocation,
    val savedLocations: List<WeatherLocation>,
    val notificationSettings: NotificationSettings,
)
