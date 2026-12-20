package com.example.weather

import android.Manifest
import android.app.Application
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.weather.data.model.AppUpdateInfo
import com.example.weather.data.model.NotificationSettings
import com.example.weather.data.model.PresetLocations
import com.example.weather.data.model.WeatherLocation
import com.example.weather.data.model.isDeviceLocation
import com.example.weather.location.LocationProvider
import com.example.weather.location.RefreshTarget
import com.example.weather.location.foregroundTargets
import com.example.weather.notification.NotificationOnboarding
import com.example.weather.notification.NotificationRequest
import com.example.weather.notification.OnboardingStep
import com.example.weather.ui.HomeScreen
import com.example.weather.ui.NotificationOnboardingDialog
import com.example.weather.ui.WeatherTheme
import com.example.weather.widget.installedWeatherWidgets
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        AppServices.init(this)

        setContent {
            WeatherTheme {
                val viewModel: WeatherViewModel = viewModel()
                val state by viewModel.uiState.collectAsState()
                val lifecycleOwner = LocalLifecycleOwner.current
                DisposableEffect(lifecycleOwner, viewModel) {
                    val observer = LifecycleEventObserver { _, event ->
                        when (event) {
                            Lifecycle.Event.ON_START -> viewModel.startForegroundRefresh()
                            Lifecycle.Event.ON_STOP -> viewModel.stopForegroundRefresh()
                            else -> Unit
                        }
                    }
                    lifecycleOwner.lifecycle.addObserver(observer)
                    if (lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) {
                        viewModel.startForegroundRefresh()
                    }
                    onDispose {
                        lifecycleOwner.lifecycle.removeObserver(observer)
                        viewModel.stopForegroundRefresh()
                    }
                }
                val onboarding = remember { NotificationOnboarding(applicationContext) }
                var onboardingStep by remember { mutableStateOf(onboarding.currentStep()) }
                // Shown after the first-launch location prompt so two requests never stack.
                var readyForOnboarding by remember { mutableStateOf(false) }
                DisposableEffect(lifecycleOwner) {
                    val observer = LifecycleEventObserver { _, event ->
                        // Back from system settings or the permission prompt: re-read the state.
                        if (event == Lifecycle.Event.ON_RESUME) onboardingStep = onboarding.currentStep()
                    }
                    lifecycleOwner.lifecycle.addObserver(observer)
                    onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
                }
                val notificationLauncher = rememberLauncherForActivityResult(
                    ActivityResultContracts.RequestPermission(),
                ) { onboardingStep = onboarding.currentStep() }

                val permissionLauncher = rememberLauncherForActivityResult(
                    ActivityResultContracts.RequestMultiplePermissions(),
                ) { permissions ->
                    readyForOnboarding = true
                    val askedLocation =
                        permissions.containsKey(Manifest.permission.ACCESS_FINE_LOCATION) ||
                            permissions.containsKey(Manifest.permission.ACCESS_COARSE_LOCATION)
                    val locationGranted =
                        permissions[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
                            permissions[Manifest.permission.ACCESS_COARSE_LOCATION] == true
                    if (!askedLocation) {
                        return@rememberLauncherForActivityResult
                    } else if (locationGranted) {
                        viewModel.refreshUsingDeviceLocation()
                    } else {
                        viewModel.refreshSelected()
                    }
                }

                val useDevice: () -> Unit = {
                    if (viewModel.needsPermissionPrompt()) {
                        permissionLauncher.launch(locationPermissions())
                    } else {
                        viewModel.refreshUsingDeviceLocation()
                    }
                }

                LaunchedEffect(Unit) {
                    if (viewModel.shouldPromptOnLaunch()) {
                        permissionLauncher.launch(locationPermissions())
                    } else {
                        readyForOnboarding = true
                    }
                    viewModel.checkForUpdate()
                }

                WeatherApp(
                    state = state,
                    appVersionName = BuildConfig.VERSION_NAME,
                    onRefreshLocation = viewModel::refreshSelected,
                    onUseDeviceLocation = useDevice,
                    onSelectLocation = { location ->
                        if (location.isDeviceLocation()) useDevice() else viewModel.selectLocation(location)
                    },
                    onSearchLocations = viewModel::searchLocations,
                    onMoveLocation = viewModel::moveLocation,
                    onDeleteLocation = viewModel::deleteLocation,
                    onUpdateNotificationSettings = viewModel::updateNotificationSettings,
                    onCheckUpdate = { viewModel.checkForUpdate(manual = true) },
                    onDismissUpdateCheckMessage = viewModel::dismissUpdateCheckMessage,
                    onInstallUpdate = viewModel::installUpdate,
                    onOpenUpdateInBrowser = viewModel::openUpdateInBrowser,
                    onDismissUpdate = viewModel::dismissUpdate,
                    onDismissInstallError = viewModel::dismissInstallError,
                )

                val step = onboardingStep
                if (readyForOnboarding && step != null) {
                    NotificationOnboardingDialog(
                        step = step,
                        onAllow = {
                            // One answer per step: if the user then declines, don't ask again.
                            onboarding.dismiss(step)
                            onboardingStep = onboarding.currentStep()
                            when (step) {
                                OnboardingStep.NOTIFICATIONS -> when (onboarding.notificationRequest(this@MainActivity)) {
                                    NotificationRequest.SYSTEM_PROMPT -> {
                                        onboarding.markNotificationsAsked()
                                        notificationLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                    }
                                    NotificationRequest.APP_SETTINGS ->
                                        runCatching { startActivity(onboarding.appNotificationSettingsIntent()) }
                                }
                                OnboardingStep.EXACT_ALARM ->
                                    onboarding.exactAlarmSettingsIntent()?.let { runCatching { startActivity(it) } }
                            }
                        },
                        onLater = {
                            onboarding.dismiss(step)
                            onboardingStep = onboarding.currentStep()
                        },
                    )
                }
            }
        }
    }
}

class WeatherViewModel(application: Application) : AndroidViewModel(application) {
    private val repository = AppServices.repository
    private val locationProvider = LocationProvider(application)
    private val _uiState = MutableStateFlow(WeatherUiState())
    val uiState: StateFlow<WeatherUiState> = _uiState.asStateFlow()
    private var locationSearchJob: Job? = null
    private var locationSearchSequence = 0
    private var widgetRefreshJob: Job? = null
    private var foregroundRefreshJob: Job? = null
    private var visible = false

    init {
        viewModelScope.launch {
            combine(
                repository.selectedLocation,
                repository.savedLocations,
                repository.notificationSettings,
            ) { location, savedLocations, notificationSettings ->
                WeatherStateBundle(location, savedLocations, notificationSettings)
            }.collect { bundle ->
                _uiState.update {
                    it.copy(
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

    fun refreshSelected() = scheduleRefresh()

    fun startForegroundRefresh() {
        if (visible) return
        visible = true
        _uiState.update { it.copy(foregroundActive = true) }
        scheduleRefresh()
    }

    fun stopForegroundRefresh() {
        visible = false
        foregroundRefreshJob?.cancel()
        foregroundRefreshJob = null
        widgetRefreshJob?.cancel()
        widgetRefreshJob = null
        _uiState.update { it.copy(foregroundActive = false, verifiedLocation = null, isLocating = false) }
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
                    RefreshTarget.Locating -> _uiState.update {
                        it.copy(isLocating = true, locationError = null)
                    }
                    is RefreshTarget.Current -> {
                        val fix = target.fix
                        repository.saveLocation(fix.location)
                        _uiState.update {
                            it.copy(isLocating = false, verifiedLocation = fix.location)
                        }
                        refreshWidgetsFor(fix.location)
                    }
                    is RefreshTarget.Unavailable -> {
                        // Never overwrite saved coordinates or refresh an old device fix as if it were new.
                        val previous = target.previous
                        if (previous == null) refreshWidgetsFor(PresetLocations.first())
                        val reason = if (needsPermissionPrompt()) {
                            "位置情報の許可が必要です。"
                        } else {
                            "現在地を取得できませんでした。位置情報の設定を確認して再試行してください。"
                        }
                        val message = when {
                            previous == null -> reason + "初期地点の${PresetLocations.first().name}を表示します。"
                            previous.isDeviceLocation() -> reason
                            else -> reason + "${previous.name}のまま表示します。"
                        }
                        _uiState.update { it.copy(isLocating = false, verifiedLocation = null, locationError = message) }
                        if (previous?.isDeviceLocation() == true) repository.locationUnavailable(previous)
                    }
                    is RefreshTarget.Pinned -> {
                        _uiState.update { it.copy(isLocating = false, verifiedLocation = null, locationError = null) }
                        refreshWidgetsFor(target.location)
                    }
                }
            }
        }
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
                            locationSearchMessage = when {
                                results.isEmpty() -> "「$normalized」は見つかりません。綴りや言語を変えてください"
                                result.isSuggestion -> "「$normalized」に一致する地名がないため、近い綴りの候補を表示しています"
                                else -> "${results.size}件見つかりました"
                            },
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

    fun dismissInstallError() {
        _uiState.update { it.copy(installError = null) }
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
                        it.copy(installError = error.message ?: "更新APKを開けませんでした。")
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

    private fun refreshWidgetsFor(location: WeatherLocation) {
        widgetRefreshJob?.cancel()
        // This foreground path gives a CURRENT widget a fresh fix even on devices
        // that do not allow background location. No forecast is needed for the map.
        if (installedWeatherWidgets(getApplication<Application>()).isEmpty()) return
        widgetRefreshJob = viewModelScope.launch {
            launch { repository.refreshWidgets(refreshing = location) }
            repository.refresh(location)
        }
    }
}

internal fun nextAlignedWeatherRefreshDelay(nowMillis: Long): Long {
    val remainder = Math.floorMod(nowMillis, FOREGROUND_REFRESH_INTERVAL_MILLIS)
    val candidate = Math.floorMod(FOREGROUND_REFRESH_OFFSET_MILLIS - remainder, FOREGROUND_REFRESH_INTERVAL_MILLIS)
    return if (candidate < MIN_FOREGROUND_INITIAL_DELAY_MILLIS) {
        candidate + FOREGROUND_REFRESH_INTERVAL_MILLIS
    } else {
        candidate
    }
}

private const val FOREGROUND_REFRESH_INTERVAL_MILLIS = 10 * 60 * 1000L
private const val FOREGROUND_REFRESH_OFFSET_MILLIS = 5 * 60 * 1000L
private const val MIN_FOREGROUND_INITIAL_DELAY_MILLIS = 60 * 1000L

private fun locationPermissions(): Array<String> = arrayOf(
    Manifest.permission.ACCESS_FINE_LOCATION,
    Manifest.permission.ACCESS_COARSE_LOCATION,
)

data class WeatherUiState(
    val selectedLocation: WeatherLocation = PresetLocations.first(),
    val savedLocations: List<WeatherLocation> = PresetLocations,
    val searchResults: List<WeatherLocation> = emptyList(),
    val locationSearchMessage: String? = null,
    val updateInfo: AppUpdateInfo? = null,
    val notificationSettings: NotificationSettings = NotificationSettings(),
    val isLocating: Boolean = false,
    val verifiedLocation: WeatherLocation? = null,
    val isSearchingLocation: Boolean = false,
    val isCheckingUpdate: Boolean = false,
    val isDownloadingUpdate: Boolean = false,
    val updateCheckMessage: String? = null,
    val locationError: String? = null,
    val installError: String? = null,
    val selectionLoaded: Boolean = false,
    val foregroundActive: Boolean = false,
)

private data class WeatherStateBundle(
    val location: WeatherLocation,
    val savedLocations: List<WeatherLocation>,
    val notificationSettings: NotificationSettings,
)

@Composable
private fun WeatherApp(
    state: WeatherUiState,
    appVersionName: String,
    onRefreshLocation: () -> Unit,
    onUseDeviceLocation: () -> Unit,
    onSelectLocation: (WeatherLocation) -> Unit,
    onSearchLocations: (String) -> Unit,
    onMoveLocation: (WeatherLocation, Int) -> Unit,
    onDeleteLocation: (WeatherLocation) -> Unit,
    onUpdateNotificationSettings: (NotificationSettings) -> Unit,
    onCheckUpdate: () -> Unit,
    onDismissUpdateCheckMessage: () -> Unit,
    onInstallUpdate: () -> Unit,
    onOpenUpdateInBrowser: () -> Unit,
    onDismissUpdate: () -> Unit,
    onDismissInstallError: () -> Unit,
) {
    Surface(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        color = MaterialTheme.colorScheme.background,
    ) {
        HomeScreen(
            state = state,
            appVersionName = appVersionName,
            onRefreshLocation = onRefreshLocation,
            onUseDeviceLocation = onUseDeviceLocation,
            onSelectLocation = onSelectLocation,
            onSearchLocations = onSearchLocations,
            onMoveLocation = onMoveLocation,
            onDeleteLocation = onDeleteLocation,
            onUpdateNotificationSettings = onUpdateNotificationSettings,
            onCheckUpdate = onCheckUpdate,
            onDismissUpdateCheckMessage = onDismissUpdateCheckMessage,
            onDismissInstallError = onDismissInstallError,
        )
    }

    val updateInfo = state.updateInfo
    if (updateInfo != null) {
        AlertDialog(
            onDismissRequest = onDismissUpdate,
            title = { Text("アップデートがあります") },
            text = {
                Text(
                    if (state.isDownloadingUpdate) {
                        "version ${updateInfo.versionName} をダウンロードしています。"
                    } else {
                        "新しい version ${updateInfo.versionName} をインストールできます。初回だけ「この提供元のアプリを許可」が必要な場合があります。"
                    },
                )
            },
            confirmButton = {
                Row {
                    TextButton(
                        onClick = onOpenUpdateInBrowser,
                        enabled = !state.isDownloadingUpdate,
                    ) {
                        Text("ブラウザで開く")
                    }
                    TextButton(
                        onClick = onInstallUpdate,
                        enabled = !state.isDownloadingUpdate,
                    ) {
                        Text(if (state.isDownloadingUpdate) "準備中" else "更新する")
                    }
                }
            },
            dismissButton = {
                TextButton(onClick = onDismissUpdate, enabled = !state.isDownloadingUpdate) {
                    Text("あとで")
                }
            },
        )
    }
}
