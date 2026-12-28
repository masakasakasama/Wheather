package com.example.weather.ui.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Snackbar
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.weather.data.model.DailyWeather
import com.example.weather.data.model.DisasterSummary
import com.example.weather.data.model.agedTo
import com.example.weather.data.model.appliesTo
import com.example.weather.data.model.currentCondition
import com.example.weather.data.model.forecastZoneId
import com.example.weather.data.model.isStale
import com.example.weather.data.model.showsRainRadar
import com.example.weather.data.model.weatherScene
import com.example.weather.ui.WeatherUiState
import com.example.weather.ui.place.landmarkFor
import com.example.weather.ui.place.rememberDisplayPlaceName
import com.example.weather.ui.sky.WeatherStage
import kotlinx.coroutines.delay
import java.time.Instant

@Composable
internal fun HomeScreen(state: WeatherUiState, appVersionName: String, actions: HomeActions) {
    var showLocations by remember { mutableStateOf(false) }
    var showSettings by remember { mutableStateOf(false) }
    var selectedDay by remember(state.selectedLocation) { mutableStateOf<DailyWeather?>(null) }
    val location = state.selectedLocation
    val placeName = headerPlaceName(state)

    // targetSdk 35+ is always edge-to-edge: keep content clear of the status bar,
    // display cutout and gesture/navigation bar.
    val navigationBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val nowMillis = rememberNowMillis()
    // Everything below draws this one: an old forecast must not keep its old "now".
    val snapshot = remember(state.snapshot, nowMillis / 60_000) { state.snapshot?.agedTo(nowMillis) }
    val fetchedText = snapshot
        ?.takeIf { it.isStale(nowMillis) || state.showsPreviousPlace }
        ?.let { fetchedForecastText(it.updatedAtMillis, nowMillis) }
    val forecastTime = snapshot?.let { Instant.ofEpochMilli(nowMillis).atZone(it.forecastZoneId()).toLocalDateTime() }
    val regional = state.regionalForecastForSelected(nowMillis)
    val currentObservation = state.readingForSelectedLocation()?.observation
    val condition = snapshot?.currentCondition(nowMillis, currentObservation)
    val live = weatherScene(condition?.weatherCode)
    val listState = rememberLazyListState()
    val swipeOffset = rememberLocationSwipeOffset()
    val shift = Modifier.locationSwipeShift(swipeOffset)
    WeatherStage(live, landmarkFor(state.selectedLocation)) {
        LazyColumn(
            state = listState,
            modifier = Modifier
                .fillMaxSize()
                .locationSwipe(swipeOffset, state.savedLocations, state.selectedLocation, actions.onSelectLocation)
                .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal)),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 60.dp + navigationBottom),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                HomeHeader(
                    state = state,
                    name = placeName,
                    nowMillis = nowMillis,
                    actions = actions,
                    onLocations = { showLocations = true },
                    onSettings = { showSettings = true },
                )
            }

            if (snapshot != null && forecastTime != null) {
                item(key = "forecast_days") {
                    Column(shift, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        TodayTomorrowSection(snapshot, forecastTime) { selectedDay = it }
                        // The regional text is for the selected position, so not compared with another one.
                        if (regional != null && !state.showsPreviousPlace) {
                            RegionalSnowHeadsUp(snapshot, regional, forecastTime)
                        }
                    }
                }
                item(key = "forecast_hours") { Box(shift) { HourlySection(snapshot, forecastTime, condition, fetchedText) } }
            }
            if (regional != null) item(key = "official_regional_forecast") {
                Box(shift) { OfficialRegionalSection(regional, nowMillis) }
            }

            state.errorMessage?.let { message ->
                item { ErrorBar(message, actions.onDismissError) }
            }

            if (snapshot == null) {
                // Before the stored selection arrives there is nothing to wait for or retry yet.
                if (state.selectionLoaded) {
                    item { LoadingPanel(state.isLocating, state.isRefreshing, actions.onRefresh, shift) }
                }
            } else {
                state.disasterSummary
                    ?.takeIf { it.appliesTo(state.selectedLocation) && it.hasImportantInfo }
                    ?.let { disaster -> item { DisasterCard(disaster, shift) } }

                // The map only earns its space when it is raining or rain is due within 3 hours.
                if (snapshot.showsRainRadar(nowMillis, observation = currentObservation)) item(key = "rain_radar") {
                    // Under the name "前回の地点" the map has to show that place too.
                    val center = if (state.showsPreviousPlace) snapshot.location else location
                    Box(shift) { RadarSection(center, placeName, snapshot.updatedAtMillis) }
                }
                item { Box(shift) { TwoWeekSection(snapshot) { selectedDay = it } } }
                item { Box(shift) { MetricsSection(snapshot) } }
                item { Box(shift) { SourcesSection(snapshot, state, nowMillis) } }
            }
        }
    }

    if (showLocations) {
        LocationDialog(
            state = state,
            onDismiss = { showLocations = false },
            onSearchLocations = actions.onSearchLocations,
            onSelectLocation = {
                actions.onSelectLocation(it)
                showLocations = false
            },
            onReorderLocations = actions.onReorderLocations,
            onDeleteLocation = actions.onDeleteLocation,
            onUseDeviceLocation = {
                actions.onUseDeviceLocation()
                showLocations = false
            },
        )
    }

    if (showSettings) {
        SettingsDialog(
            settings = state.notificationSettings,
            appVersionName = appVersionName,
            isCheckingUpdate = state.isCheckingUpdate,
            updateCheckMessage = state.updateCheckMessage,
            onCheckUpdate = actions.onCheckUpdate,
            onDismiss = {
                showSettings = false
                actions.onDismissUpdateCheckMessage()
            },
            onSave = {
                actions.onUpdateNotificationSettings(it)
                showSettings = false
                actions.onDismissUpdateCheckMessage()
            },
        )
    }

    selectedDay?.let { day -> DayDetailDialog(day, snapshot, forecastTime, onDismiss = { selectedDay = null }) }
}

/** Do not geocode stale coordinates or show two different names while the radar reloads. */
@Composable
private fun headerPlaceName(state: WeatherUiState): String = if (
    state.isDeviceLocationUnverified || state.showsPreviousPlace
) {
    if (state.snapshot == null) "現在地" else "前回の地点"
} else {
    rememberDisplayPlaceName(state.selectedLocation)
}

/** Ages the labels even when the app remains open and the next request fails. */
@Composable
private fun rememberNowMillis(): Long {
    val nowMillis by produceState(System.currentTimeMillis()) {
        while (true) {
            value = System.currentTimeMillis()
            delay(15_000L)
        }
    }
    return nowMillis
}

@Composable
private fun ErrorBar(message: String, onDismiss: () -> Unit) {
    Snackbar(
        containerColor = HomeColors.ErrorPanel,
        contentColor = HomeColors.Text,
        action = { TextButton(onClick = onDismiss) { Text("閉じる") } },
    ) { Text(message) }
}

@Composable
private fun LoadingPanel(isLocating: Boolean, isRefreshing: Boolean, onRetry: () -> Unit, modifier: Modifier) {
    Box(modifier.fillMaxWidth().height(300.dp), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            if (isLocating || isRefreshing) {
                CircularProgressIndicator(color = HomeColors.Accent)
                Spacer(Modifier.height(14.dp))
                Text(if (isLocating) "現在地を確認しています" else "天気を取得しています", color = HomeColors.Muted)
            } else {
                TextButton(onClick = onRetry) { Text("再試行") }
            }
        }
    }
}

@Composable
private fun DisasterCard(disaster: DisasterSummary, modifier: Modifier) {
    Card(
        modifier = modifier,
        colors = CardDefaults.cardColors(containerColor = HomeColors.DisasterPanel),
        shape = RoundedCornerShape(20.dp),
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
            Text("重要な気象情報", color = HomeColors.Red, fontWeight = FontWeight.Bold, fontSize = 12.sp)
            Text(
                disaster.warningHeadline ?: disaster.activeWarnings.firstOrNull() ?: "台風・防災情報があります",
                color = HomeColors.Text,
                fontWeight = FontWeight.SemiBold,
                fontSize = 15.sp,
            )
        }
    }
}
