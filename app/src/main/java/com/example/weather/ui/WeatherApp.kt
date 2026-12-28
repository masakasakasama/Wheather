package com.example.weather.ui

import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.weather.BuildConfig
import com.example.weather.data.model.isDeviceLocation
import com.example.weather.ui.home.HomeActions
import com.example.weather.ui.home.HomeScreen

/** The whole app below the theme: state, permission prompts, the home screen and its dialogs. */
@Composable
internal fun WeatherApp() {
    val viewModel: WeatherViewModel = viewModel()
    val state by viewModel.uiState.collectAsState()
    ForegroundRefreshEffect(viewModel)
    // Shown after the first-launch location prompt so two requests never stack.
    var readyForOnboarding by remember { mutableStateOf(false) }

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

    val actions = remember(viewModel, permissionLauncher) {
        homeActions(viewModel, askForLocation = { permissionLauncher.launch(locationPermissions()) })
    }

    LaunchedEffect(Unit) {
        if (viewModel.shouldPromptOnLaunch()) {
            permissionLauncher.launch(locationPermissions())
        } else {
            readyForOnboarding = true
        }
        viewModel.checkForUpdate()
    }

    Surface(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        color = MaterialTheme.colorScheme.background,
    ) {
        HomeScreen(state = state, appVersionName = BuildConfig.VERSION_NAME, actions = actions)
    }

    state.updateInfo?.let { updateInfo ->
        UpdateDialog(
            updateInfo = updateInfo,
            isDownloading = state.isDownloadingUpdate,
            onInstall = viewModel::installUpdate,
            onOpenInBrowser = viewModel::openUpdateInBrowser,
            onDismiss = viewModel::dismissUpdate,
        )
    }

    NotificationOnboardingHost(ready = readyForOnboarding)
}

private fun homeActions(viewModel: WeatherViewModel, askForLocation: () -> Unit): HomeActions {
    val useDevice: () -> Unit = {
        if (viewModel.needsPermissionPrompt()) askForLocation() else viewModel.refreshUsingDeviceLocation()
    }
    return HomeActions(
        onRefresh = viewModel::refreshSelected,
        onUseDeviceLocation = useDevice,
        onSelectLocation = { location ->
            if (location.isDeviceLocation()) useDevice() else viewModel.selectLocation(location)
        },
        onSearchLocations = viewModel::searchLocations,
        onReorderLocations = viewModel::reorderLocations,
        onDeleteLocation = viewModel::deleteLocation,
        onUpdateNotificationSettings = viewModel::updateNotificationSettings,
        onCheckUpdate = { viewModel.checkForUpdate(manual = true) },
        onDismissUpdateCheckMessage = viewModel::dismissUpdateCheckMessage,
        onDismissError = viewModel::dismissError,
    )
}

/** Refreshes only while the screen is at least started. */
@Composable
private fun ForegroundRefreshEffect(viewModel: WeatherViewModel) {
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
}

private fun locationPermissions(): Array<String> = arrayOf(
    Manifest.permission.ACCESS_FINE_LOCATION,
    Manifest.permission.ACCESS_COARSE_LOCATION,
)
