package com.example.weather.ui.home

import androidx.compose.runtime.Immutable
import com.example.weather.data.model.NotificationSettings
import com.example.weather.data.model.WeatherLocation

/** Everything the home screen can ask the app to do. */
@Immutable
internal class HomeActions(
    val onRefresh: () -> Unit,
    val onUseDeviceLocation: () -> Unit,
    val onSelectLocation: (WeatherLocation) -> Unit,
    val onSearchLocations: (String) -> Unit,
    /** The second value is the step in the saved list: -1 up, +1 down. */
    val onMoveLocation: (WeatherLocation, Int) -> Unit,
    val onDeleteLocation: (WeatherLocation) -> Unit,
    val onUpdateNotificationSettings: (NotificationSettings) -> Unit,
    val onCheckUpdate: () -> Unit,
    val onDismissUpdateCheckMessage: () -> Unit,
    val onDismissError: () -> Unit,
)
