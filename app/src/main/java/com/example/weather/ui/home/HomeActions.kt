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
    /** All saved places as identity keys, in their new order. */
    val onReorderLocations: (List<String>) -> Unit,
    val onDeleteLocation: (WeatherLocation) -> Unit,
    val onUpdateNotificationSettings: (NotificationSettings) -> Unit,
    val onCheckUpdate: () -> Unit,
    val onDismissUpdateCheckMessage: () -> Unit,
    val onDismissError: () -> Unit,
)
