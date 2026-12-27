package com.example.weather.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.LocationOn
import androidx.compose.material.icons.outlined.MyLocation
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Snackbar
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.produceState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import android.content.Intent
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.example.weather.data.model.WeatherScene
import com.example.weather.data.model.hasRain
import com.example.weather.data.model.weatherScene
import com.example.weather.widget.WidgetConfigActivity
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.weather.WeatherUiState
import com.example.weather.data.api.JmaRegionalForecast
import com.example.weather.data.api.JmaForecastZone
import com.example.weather.data.model.CurrentCondition
import com.example.weather.data.model.CurrentTemperatureKind
import com.example.weather.data.model.DailyWeather
import com.example.weather.data.model.HourlyWeather
import com.example.weather.data.model.NotificationSettings
import com.example.weather.data.model.WeatherLocation
import com.example.weather.data.model.WeatherSnapshot
import com.example.weather.data.model.appliesTo
import com.example.weather.data.model.RainNow
import com.example.weather.data.model.currentCondition
import com.example.weather.data.model.hasRainRadar
import com.example.weather.data.model.isSnowCode
import com.example.weather.data.model.radarProviderName
import com.example.weather.data.model.effectivePrecipitationSum
import com.example.weather.data.model.forecastDays
import com.example.weather.data.model.forecastZoneId
import com.example.weather.data.model.freshRadarNowcast
import com.example.weather.data.model.hasFreshObservation
import com.example.weather.data.model.isDeviceLocation
import com.example.weather.data.model.isInJapan
import com.example.weather.data.model.sameSavedPlaceAs
import com.example.weather.data.model.showsRainRadar
import com.example.weather.data.model.shortName
import com.example.weather.data.model.weatherLabel
import kotlinx.coroutines.delay
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

private val RedesignBlue = Color(0xFF9EDFFF)
private val RedesignText = Color(0xFFF2F7FC)
private val RedesignMuted = Color(0xFFC0D2E4)
private val RedesignSoftBlue = Color(0xFF17283B)
private val RedesignRed = Color(0xFFFF7D70)
private val RedesignWarm = Color(0xFFFFD1AF)
private val RedesignLow = Color(0xFFACD9FF)
private val RedesignTrack = Color(0xFF223042)
private val RedesignDivider = Color(0x20FFFFFF)

@Composable
fun RedesignedHomeScreen(
    state: WeatherUiState,
    appVersionName: String,
    onRefresh: () -> Unit,
    onUseDeviceLocation: () -> Unit,
    onSelectLocation: (WeatherLocation) -> Unit,
    onSearchLocations: (String) -> Unit,
    onMoveLocation: (WeatherLocation, Int) -> Unit,
    onDeleteLocation: (WeatherLocation) -> Unit,
    onUpdateNotificationSettings: (NotificationSettings) -> Unit,
    onCheckUpdate: () -> Unit,
    onDismissUpdateCheckMessage: () -> Unit,
    onDismissError: () -> Unit,
) {
    var showLocations by remember { mutableStateOf(false) }
    var showSettings by remember { mutableStateOf(false) }
    var selectedDay by remember(state.selectedLocation) { mutableStateOf<DailyWeather?>(null) }
    val snapshot = state.snapshot
    val location = state.selectedLocation
    // Do not geocode stale coordinates or show two different names while the radar reloads.
    val placeName = if (location.isDeviceLocation() && location != state.verifiedLocation) {
        if (snapshot == null) "現在地" else "前回の地点"
    } else {
        rememberDisplayPlaceName(location)
    }

    // targetSdk 35+ is always edge-to-edge: keep content clear of the status bar,
    // display cutout and gesture/navigation bar.
    val navigationBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    // Age the label even when the app remains open and the next request fails.
    val nowMillis by produceState(System.currentTimeMillis()) {
        while (true) {
            value = System.currentTimeMillis()
            delay(15_000L)
        }
    }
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
                .locationSwipe(swipeOffset, state.savedLocations, state.selectedLocation, onSelectLocation)
                .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal)),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 60.dp + navigationBottom),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                RedesignHeader(
                    state = state,
                    name = placeName,
                    onRefresh = onRefresh,
                    onUseDeviceLocation = onUseDeviceLocation,
                    onSelectLocation = onSelectLocation,
                    onLocations = { showLocations = true },
                    onSettings = { showSettings = true },
                )
            }

            if (snapshot != null && forecastTime != null) {
                item(key = "forecast_days") {
                    Column(shift, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        TodayTomorrowSection(snapshot, forecastTime) { selectedDay = it }
                        if (regional != null) RegionalSnowHeadsUp(snapshot, regional, forecastTime)
                    }
                }
                item(key = "forecast_hours") { Box(shift) { HourlySection(snapshot, forecastTime, condition) } }
            }
            if (regional != null) item(key = "official_regional_forecast") {
                Box(shift) { OfficialRegionalSection(regional, nowMillis) }
            }

            state.errorMessage?.let { message ->
                item {
                    Snackbar(
                        containerColor = Color(0xFF3A1E22),
                        contentColor = RedesignText,
                        action = { TextButton(onClick = onDismissError) { Text("閉じる") } },
                    ) { Text(message) }
                }
            }

            if (snapshot == null) {
                item {
                    Box(shift.fillMaxWidth().height(300.dp), contentAlignment = Alignment.Center) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            if (state.isLocating || state.isRefreshing) {
                                CircularProgressIndicator(color = RedesignBlue)
                                Spacer(Modifier.height(14.dp))
                                Text(if (state.isLocating) "現在地を確認しています" else "天気を取得しています", color = RedesignMuted)
                            } else {
                                TextButton(onClick = onRefresh) { Text("再試行") }
                            }
                        }
                    }
                }
            } else {
                state.disasterSummary
                    ?.takeIf { it.appliesTo(state.selectedLocation) && it.hasImportantInfo }
                    ?.let { disaster ->
                        item {
                            Card(
                                modifier = shift,
                                colors = CardDefaults.cardColors(containerColor = Color(0xCC351C1E)),
                                shape = RoundedCornerShape(20.dp),
                            ) {
                                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                                    Text("重要な気象情報", color = RedesignRed, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                                    Text(
                                        disaster.warningHeadline ?: disaster.activeWarnings.firstOrNull() ?: "台風・防災情報があります",
                                        color = RedesignText,
                                        fontWeight = FontWeight.SemiBold,
                                        fontSize = 15.sp,
                                    )
                                }
                            }
                        }
                    }

                // The map only earns its space when it is raining or rain is due within 3 hours.
                if (snapshot.showsRainRadar(nowMillis, observation = currentObservation)) item(key = "rain_radar") {
                    Box(shift) { RadarSection(location, placeName, snapshot.updatedAtMillis) }
                }
                item { Box(shift) { TwoWeekSection(snapshot) { selectedDay = it } } }
                item { Box(shift) { MetricsSection(snapshot) } }
                item { Box(shift) { SourcesSection(snapshot, state, nowMillis) } }
            }
        }
    }

    if (showLocations) {
        RedesignLocationDialog(
            state = state,
            onDismiss = { showLocations = false },
            onSearchLocations = onSearchLocations,
            onSelectLocation = {
                onSelectLocation(it)
                showLocations = false
            },
            onMoveLocation = onMoveLocation,
            onDeleteLocation = onDeleteLocation,
            onUseDeviceLocation = {
                onUseDeviceLocation()
                showLocations = false
            },
        )
    }

    if (showSettings) {
        RedesignSettingsDialog(
            settings = state.notificationSettings,
            appVersionName = appVersionName,
            isCheckingUpdate = state.isCheckingUpdate,
            updateCheckMessage = state.updateCheckMessage,
            onCheckUpdate = onCheckUpdate,
            onDismiss = {
                showSettings = false
                onDismissUpdateCheckMessage()
            },
            onSave = {
                onUpdateNotificationSettings(it)
                showSettings = false
                onDismissUpdateCheckMessage()
            },
        )
    }

    selectedDay?.let { day ->
        AlertDialog(
            onDismissRequest = { selectedDay = null },
            title = { Text("${day.date} の予報") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        ForecastIcon(day.weatherCode, Modifier.size(32.dp))
                        Spacer(Modifier.width(8.dp))
                        val summary = if (snapshot != null && forecastTime != null) {
                            runCatching { LocalDate.parse(day.date) }.getOrNull()
                                ?.let { dayWeatherLabel(day, snapshot, it, forecastTime) }
                        } else null
                        Text(summary ?: weatherLabel(day.weatherCode), fontSize = 22.sp, fontWeight = FontWeight.Bold)
                    }
                    Text("最高 ${day.maxTemperatureC.tempText()} / 最低 ${day.minTemperatureC.tempText()}")
                    Text("降水確率 ${day.maxPrecipitationProbability?.let { "$it%" } ?: "--"} / 雨量 ${day.precipitationSumMm.mmText()}")
                }
            },
            confirmButton = { TextButton(onClick = { selectedDay = null }) { Text("閉じる") } },
        )
    }
}

@Composable
private fun RegionalSnowHeadsUp(snapshot: WeatherSnapshot, regional: JmaRegionalForecast, now: LocalDateTime) {
    val today = now.toLocalDate()
    val notices = listOf("今日" to today, "明日" to today.plusDays(1)).mapNotNull { (label, date) ->
        val code = snapshot.daily.firstOrNull { it.date == date.toString() }?.weatherCode
        val modelSnow = weatherScene(code) in listOf(WeatherScene.SNOW, WeatherScene.SNOW_SHOWER) ||
            rainSnowSummary(snapshot.hourly, date, now) != null
        regionalSnowNotice(regional.weatherByDate[date], modelSnow)?.let { "$label：$it" }
    }
    if (notices.isEmpty()) return
    FlowRow(
        Modifier.fillMaxWidth().background(Color(0x282985A8), RoundedCornerShape(12.dp))
            .padding(horizontal = 11.dp, vertical = 7.dp),
        horizontalArrangement = Arrangement.spacedBy(9.dp),
        verticalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        Text("気象庁・${regional.areaName}", color = RedesignBlue, fontSize = 11.sp)
        notices.forEach { Text(it, color = RedesignText, fontSize = 12.sp, fontWeight = FontWeight.SemiBold) }
    }
}

/** One-line German local time; ticks on minute boundaries only while the screen is visible. */
@Composable
private fun GermanyClock() {
    val owner = LocalLifecycleOwner.current
    var now by remember { mutableStateOf(System.currentTimeMillis()) }
    LaunchedEffect(owner) {
        owner.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while (true) {
                now = System.currentTimeMillis()
                delay(HomePresentation.millisToNextMinute(System.currentTimeMillis()))
            }
        }
    }
    val label = HomePresentation.germanyTimeLabel(now)
    val description = "ドイツの現地時間 " + label.removePrefix("ドイツ ").replace("・", "、")
    Text(
        "${HomePresentation.flagEmoji("DE")} $label",
        Modifier.padding(bottom = 4.dp).semantics { contentDescription = description },
        color = RedesignMuted,
        fontSize = 12.sp,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
    )
}

@Composable
private fun RedesignHeader(
    state: WeatherUiState,
    name: String,
    onRefresh: () -> Unit,
    onUseDeviceLocation: () -> Unit,
    onSelectLocation: (WeatherLocation) -> Unit,
    onLocations: () -> Unit,
    onSettings: () -> Unit,
) {
    val location = state.selectedLocation
    val unverified = location.isDeviceLocation() && location != state.verifiedLocation
    val actions: @Composable () -> Unit = {
        Row {
            HeaderButton(onUseDeviceLocation) { Icon(Icons.Outlined.MyLocation, "現在地に切り替え", Modifier.size(22.dp)) }
            HeaderButton(onRefresh, enabled = !state.isRefreshing) {
                if (state.isRefreshing) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp, color = RedesignBlue)
                else Icon(Icons.Outlined.Refresh, "更新", Modifier.size(20.dp))
            }
            HeaderButton(onSettings) { Icon(Icons.Outlined.Settings, "設定", Modifier.size(22.dp)) }
            HeaderButton(onLocations) { Icon(Icons.Outlined.Add, "地点を追加・管理", Modifier.size(22.dp)) }
        }
    }
    Column {
        GermanyClock()
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            val stacked = maxWidth < 192.dp + with(LocalDensity.current) { 100.sp.toDp() }
            Column {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            val flag = location.flagEmoji()
                            if (flag != null) {
                                FlagBadge(flag, size = if (stacked) 24.dp else 28.dp)
                                Spacer(Modifier.width(8.dp))
                            } else {
                                Icon(Icons.Outlined.LocationOn, null, Modifier.size(16.dp), tint = RedesignText)
                                Spacer(Modifier.width(4.dp))
                            }
                            Text(name, Modifier.weight(1f, fill = false), color = Color.White, fontWeight = FontWeight.SemiBold,
                                fontSize = if (stacked) 18.sp else 21.sp, maxLines = 2,
                                overflow = TextOverflow.Ellipsis)
                            if (location.isDeviceLocation() && !unverified) {
                                Spacer(Modifier.width(6.dp))
                                Icon(Icons.Outlined.MyLocation, "現在地", Modifier.size(14.dp), tint = RedesignBlue)
                            }
                        }
                        Text(
                            when {
                                state.isLocating -> "現在地を確認中…"
                                unverified -> "現在地を取得できません"
                                state.isRefreshing -> "更新中…"
                                location.isDeviceLocation() && state.approximate ->
                                    "おおよその位置・天気 ${freshnessText(state.snapshot?.updatedAtMillis)}"
                                else -> "天気更新 ${freshnessText(state.snapshot?.updatedAtMillis)}"
                            },
                            color = RedesignMuted, fontSize = 12.sp,
                        )
                    }
                    if (!stacked) actions()
                }
                if (stacked) Box(Modifier.align(Alignment.End)) { actions() }
            }
        }
        val tabs = rememberLazyListState()
        val selectedIndex = state.savedLocations.indexOfFirst { it.sameSavedPlaceAs(location) }
        LaunchedEffect(selectedIndex) {
            if (selectedIndex >= 0) tabs.scrollToItem(selectedIndex)
        }
        LazyRow(state = tabs, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            items(state.savedLocations) { place ->
                val selected = place.sameSavedPlaceAs(location)
                Box(
                    Modifier.selectable(selected, role = Role.Tab) { onSelectLocation(place) }
                        .heightIn(min = 48.dp).widthIn(min = 48.dp).padding(horizontal = 4.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Row(
                        Modifier.padding(vertical = 10.dp).alpha(if (selected) 1f else .75f),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        place.flagEmoji()?.let { flag ->
                            Text(flag, fontSize = 14.sp)
                            Spacer(Modifier.width(5.dp))
                        }
                        Text(
                            if (place.isDeviceLocation()) place.shortName() else rememberDisplayPlaceName(place), color = Color.White,
                            fontSize = 14.sp, fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                            maxLines = 1,
                        )
                    }
                    if (selected) Spacer(Modifier.align(Alignment.BottomCenter).width(24.dp).height(2.dp)
                        .background(RedesignBlue, RoundedCornerShape(2.dp)))
                }
            }
        }
    }
}

/** The flag emoji in a frosted rounded tile, so it reads as a badge on any sky background. */
@Composable
private fun FlagBadge(flag: String, size: Dp) {
    Box(
        Modifier.size(size)
            .clip(RoundedCornerShape(8.dp))
            .background(Color.White.copy(alpha = 0.14f))
            .border(1.dp, Color.White.copy(alpha = 0.22f), RoundedCornerShape(8.dp)),
        contentAlignment = Alignment.Center,
    ) {
        Text(flag, fontSize = (size.value * 0.62f).sp, lineHeight = (size.value * 0.62f).sp)
    }
}

@Composable
private fun HeaderButton(onClick: () -> Unit, enabled: Boolean = true, content: @Composable () -> Unit) {
    FilledIconButton(
        onClick = onClick,
        enabled = enabled,
        modifier = Modifier.size(48.dp),
        colors = IconButtonDefaults.filledIconButtonColors(
            containerColor = Color(0x263C6889),
            contentColor = Color(0xFFE0F4FF),
            disabledContainerColor = Color.Transparent,
            disabledContentColor = RedesignMuted,
        ),
        content = content,
    )
}

// ---------------------------------------------------------------------------
// Shared section chrome
// ---------------------------------------------------------------------------

private val panelShape = RoundedCornerShape(22.dp)
private val panelTint = Brush.verticalGradient(listOf(Color(0x99102135), Color(0xB4081526)))

private fun Modifier.glassPanel() = clip(panelShape)
    .background(panelTint)
    .border(0.7.dp, Color.White.copy(alpha = .14f), panelShape)

@Composable
private fun SectionCard(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Column(
        modifier
            .fillMaxWidth()
            .glassPanel()
            .padding(vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        content = content,
    )
}

@Composable
private fun SectionTitle(title: String, subtitle: String? = null, trailing: String? = null, clock: Boolean = false) {
    val stackSubtitle = LocalDensity.current.fontScale > 1.2f
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp),
        verticalAlignment = Alignment.Bottom,
    ) {
        if (clock) {
            Icon(Icons.Outlined.Schedule, null, Modifier.size(18.dp).align(Alignment.CenterVertically), tint = RedesignBlue)
            Spacer(Modifier.width(7.dp))
        }
        Column(Modifier.weight(1f)) {
            Text(title, color = RedesignText, fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
            subtitle?.let { Text(it, color = RedesignMuted, fontSize = 11.sp) }
            if (stackSubtitle && trailing != null) Text(trailing, color = RedesignMuted, fontSize = 11.sp)
        }
        if (!stackSubtitle && trailing != null) Text(trailing, color = RedesignMuted, fontSize = 11.sp)
    }
}

// ---------------------------------------------------------------------------
// 1. Rain radar
// ---------------------------------------------------------------------------

private fun radarStatusWithoutReading(state: WeatherUiState): String = when {
    !state.selectionLoaded -> "地点を確認中"
    state.radarTarget() == null -> "現在地の確認待ち"
    else -> "${state.selectedLocation.radarProviderName().orEmpty()}レーダーを確認中"
}

@Composable
private fun RadarSection(location: WeatherLocation, name: String, updatedAt: Long) {
    SectionCard {
        SectionTitle(
            title = "雨雲レーダー",
            subtitle = "${name}周辺・気象庁の実況（5分ごと）",
        )
        RadarPreview(
            location = location,
            refreshKey = updatedAt,
            modifier = Modifier.padding(horizontal = 16.dp).fillMaxWidth().height(230.dp),
        )
        RadarLegend(Modifier.padding(horizontal = 16.dp))
    }
}

/** JMA high-resolution nowcast palette (the same colours the tiles use), mm/h. */
private val RadarLegendStops = listOf(
    Color(0xFFF2F2FF) to "0",
    Color(0xFFA0D2FF) to "1",
    Color(0xFF218CFF) to "5",
    Color(0xFF0041FF) to "10",
    Color(0xFFFAF500) to "20",
    Color(0xFFFF9900) to "30",
    Color(0xFFFF2800) to "50",
    Color(0xFFB40068) to "80",
)

@Composable
private fun RadarLegend(modifier: Modifier = Modifier) {
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(3.dp)) {
        Row(Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp))) {
            RadarLegendStops.forEach { (color, _) -> Box(Modifier.weight(1f).fillMaxHeight().background(color)) }
        }
        Row(Modifier.fillMaxWidth()) {
            RadarLegendStops.forEach { (_, label) ->
                Text(label, Modifier.weight(1f), color = RedesignMuted, fontSize = 9.sp)
            }
        }
        Text("mm/h（色は1時間あたりの降水の強さ）", color = RedesignMuted, fontSize = 9.sp)
    }
}

// ---------------------------------------------------------------------------
// 3. Hourly forecast + temperature graph
// ---------------------------------------------------------------------------

internal fun hourlyCellPixels(available: Int, minimum: Int): Int {
    val columns = (available / minimum).coerceAtLeast(1)
    return available / columns
}

@Composable
private fun HourlySection(snapshot: WeatherSnapshot, forecastTime: LocalDateTime, condition: CurrentCondition?) {
    val hourStart = forecastTime.withMinute(0).withSecond(0).withNano(0)
    val currentHourKey = snapshot.hourly.firstOrNull { hour ->
        runCatching { LocalDateTime.parse(hour.time) == hourStart }.getOrDefault(false)
    }?.time
    val hours = snapshot.hourly
        .filter { hour -> runCatching { !LocalDateTime.parse(hour.time).isBefore(hourStart) }.getOrDefault(false) }
        .take(24)
        .map { hour ->
            // Keep the observed temperature separate from model condition codes. Radar measures intensity, not phase.
            if (hour.time == currentHourKey) {
                hour.copy(
                    temperatureC = snapshot.current.temperatureC ?: hour.temperatureC,
                )
            } else {
                hour
            }
        }
    SectionCard {
        val showAmount = hours.any { (it.precipitationMm ?: 0.0) > 0.0 || weatherScene(it.weatherCode).let { s -> s.hasRain || s == WeatherScene.SNOW || s == WeatherScene.SNOW_SHOWER } }
        // With a radar reading, the "今" column shows what is observed instead of the forecast.
        val observed = condition?.takeIf { it.rain != RainNow.UNKNOWN }
        fun observedFor(hour: HourlyWeather) = observed?.takeIf { hour.time == currentHourKey }
        fun probabilityText(hour: HourlyWeather) =
            if (observedFor(hour) != null) "実測" else HomePresentation.hourlyProbabilityLabel(hour.precipitationProbability)
        fun amountText(hour: HourlyWeather): String {
            val now = observedFor(hour) ?: return hourlyAmountLabel(hour.precipitationMm)
            return when {
                now.rain != RainNow.RAINING -> "雨なし"
                isSnowCode(now.weatherCode) -> "雪あり"
                else -> "雨あり"
            }
        }
        val observedAt = observed?.observedAtMillis?.takeIf { hours.firstOrNull()?.time == currentHourKey }
        val subtitle = observedAt?.let { "今は実測 ${radarClockText(it, snapshot)}・以降は予報" } ?: "地点モデル"
        SectionTitle("1時間ごとの予報", subtitle = subtitle, trailing = if (showAmount) "降水確率・降水量" else "気温・降水確率", clock = true)
        if (hours.isEmpty()) {
            Text("時間予報を取得できません", Modifier.padding(horizontal = 16.dp), color = RedesignMuted)
            return@SectionCard
        }
        val days = snapshot.forecastDays().associateBy { it.date }
        BoxWithConstraints(Modifier.fillMaxWidth().padding(horizontal = 10.dp)) {
            val density = LocalDensity.current
            val measurer = rememberTextMeasurer()
            val minimum = remember(hours, density, showAmount, observed, currentHourKey) {
                // Fit the longest real label at the current font scale instead of reserving a wide fixed column.
                val width = hours.maxOf { hour ->
                    val labels = buildList {
                        add(hourLabel(hour.time) to 12.sp)
                        add(probabilityText(hour) to 12.sp)
                        add(HomePresentation.temperatureLabel(hour.temperatureC) to 13.sp)
                        if (showAmount) add(amountText(hour) to 11.sp)
                    }
                    labels.maxOf { (label, font) ->
                        measurer.measure(label, TextStyle(fontSize = font, fontWeight = FontWeight.SemiBold)).size.width
                    }
                }
                with(density) { maxOf(42.dp.roundToPx(), width + 5.dp.roundToPx()) }
            }
            val cellPx = hourlyCellPixels(constraints.maxWidth, minimum)
            val cell = with(density) { cellPx.toDp() }
            val viewport = cell * (constraints.maxWidth / cellPx.coerceAtLeast(1))
            val graphHeight = with(density) { 43.dp + 20.sp.toDp() }
            Column(
                Modifier.width(viewport).align(Alignment.Center).horizontalScroll(rememberScrollState())
                    .drawBehind {
                        if (hours.first().time == currentHourKey) {
                            drawRoundRect(Color(0x19C4EAFF), size = Size(cellPx.toFloat(), size.height),
                                cornerRadius = CornerRadius(14.dp.toPx()))
                        }
                    }
                    .padding(vertical = 6.dp),
            ) {
                Row {
                    hours.forEach { hour ->
                        val isNow = hour.time == currentHourKey
                        val local = if (isNow) forecastTime else LocalDateTime.parse(hour.time)
                        val day = days[local.toLocalDate().toString()]
                        Column(
                            Modifier.width(cell),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Text(
                                if (isNow) "今" else hourLabel(hour.time),
                                color = if (isNow) Color.White else RedesignMuted,
                                fontSize = 12.sp,
                                fontWeight = if (isNow) FontWeight.SemiBold else FontWeight.Normal,
                            )
                            val current = observedFor(hour)
                            ForecastIcon(if (current != null) current.weatherCode else hour.weatherCode, Modifier.size(28.dp),
                                nightAt(local.toLocalTime(), day?.sunrise, day?.sunset))
                        }
                    }
                }
                TemperatureGraph(
                    values = hours.map { it.temperatureC },
                    modifier = Modifier.width(cell * hours.size).height(graphHeight),
                )
                Row {
                    hours.forEach { hour ->
                        Text(
                            probabilityText(hour),
                            Modifier.width(cell), color = RedesignBlue, fontSize = 12.sp,
                            fontWeight = FontWeight.Medium, textAlign = TextAlign.Center,
                        )
                    }
                }
                if (showAmount) {
                    Spacer(Modifier.height(3.dp))
                    Row {
                        hours.forEach { hour ->
                            val amount = hour.precipitationMm
                            val current = observedFor(hour)
                            val wet = if (current != null) current.rain == RainNow.RAINING else amount != null && amount > 0.0
                            Text(
                                amountText(hour), Modifier.width(cell),
                                color = if (wet) Color(0xFF88DDFF) else RedesignMuted,
                                fontSize = 11.sp, fontWeight = FontWeight.Medium,
                                textAlign = TextAlign.Center, maxLines = 1,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun OfficialRegionalSection(forecast: JmaRegionalForecast, nowMillis: Long) {
    val localToday = Instant.ofEpochMilli(nowMillis).atZone(JmaForecastZone).toLocalDate()
    val days = listOf("今日" to localToday, "明日" to localToday.plusDays(1)).mapNotNull { (label, date) ->
        forecast.weatherByDate[date]?.let { label to it }
    }
    if (days.isEmpty()) return
    val issued = Instant.ofEpochMilli(forecast.issuedAtMillis).atZone(JmaForecastZone)
        .format(DateTimeFormatter.ofPattern("M/d H:mm"))
    val uriHandler = LocalUriHandler.current
    SectionCard {
        SectionTitle("気象庁の広域予報", subtitle = "${forecast.areaName} ・ $issued 発表")
        Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
            days.forEach { (label, text) ->
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(label, color = RedesignBlue, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                    Text(text, color = RedesignText, fontSize = 13.sp, modifier = Modifier.weight(1f))
                }
            }
            Text("区域全体の予報。地点ごとの時間別予報とは別です。", color = RedesignMuted, fontSize = 11.sp)
        }
        TextButton(onClick = { runCatching { uriHandler.openUri(forecast.sourceUrl) } }, modifier = Modifier.padding(horizontal = 5.dp)) {
            Text("出典：気象庁ホームページ", color = RedesignBlue, fontSize = 12.sp)
        }
    }
}

/**
 * Line graph whose points sit exactly under each hourly column (same cell width, same
 * scroll container), with the temperature written above each point.
 */
@Composable
private fun TemperatureGraph(values: List<Double?>, modifier: Modifier) {
    val known = values.filterNotNull()
    if (known.isEmpty()) {
        Spacer(modifier)
        return
    }
    val measurer = rememberTextMeasurer()
    val labelStyle = TextStyle(color = RedesignText, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
    val min = known.min()
    val max = known.max()
    Canvas(modifier) {
        val cell = size.width / values.size
        val top = 20.sp.toPx() + 5.dp.toPx()
        val bottom = size.height - 8.dp.toPx()
        fun pointAt(index: Int, value: Double) = Offset(
            x = cell * index + cell / 2f,
            y = bottom - HomePresentation.rangeFraction(value, min, max) * (bottom - top),
        )
        var previous: Offset? = null
        values.forEachIndexed { index, value ->
            if (value == null) {
                previous = null
            } else {
                val point = pointAt(index, value)
                previous?.let { drawLine(RedesignWarm, it, point, 1.35.dp.toPx(), cap = StrokeCap.Round) }
                previous = point
            }
        }
        values.forEachIndexed { index, value ->
            if (value != null) {
                val point = pointAt(index, value)
                drawCircle(RedesignWarm, radius = 2.25.dp.toPx(), center = point)
                val layout = measurer.measure(HomePresentation.temperatureLabel(value), labelStyle)
                drawText(
                    layout,
                    topLeft = Offset(point.x - layout.size.width / 2f, point.y - layout.size.height - 5.dp.toPx()),
                )
            }
        }
    }
}

// ---------------------------------------------------------------------------
// 4. Today / tomorrow
// ---------------------------------------------------------------------------

@Composable
private fun AdaptiveTiles(content: @Composable (Modifier) -> Unit) {
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val gap = Arrangement.spacedBy(12.dp)
        if (maxWidth < with(LocalDensity.current) { 304.sp.toDp() }) {
            Column(verticalArrangement = gap) { content(Modifier.fillMaxWidth()) }
        } else {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = gap) { content(Modifier.weight(1f)) }
        }
    }
}

@Composable
private fun TodayTomorrowSection(snapshot: WeatherSnapshot, now: LocalDateTime, onClick: (DailyWeather) -> Unit) {
    val today = now.toLocalDate()
    val dates = listOf(today, today.plusDays(1))
    val daily = snapshot.daily.associateBy { it.date }
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val gap = Arrangement.spacedBy(8.dp)
        val cards: @Composable (Modifier) -> Unit = { modifier ->
            dates.forEachIndexed { index, date ->
                ForecastDayTile(if (index == 0) "今日" else "明日", date, daily[date.toString()], snapshot, now, modifier, onClick)
            }
        }
        // 320–412dp phones keep two columns at normal and moderately enlarged fonts.
        // Stack only when the user's type scale makes two readable cards impossible.
        if (maxWidth < with(LocalDensity.current) { 220.sp.toDp() }) {
            Column(verticalArrangement = gap) { cards(Modifier.fillMaxWidth()) }
        } else {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = gap) { cards(Modifier.weight(1f)) }
        }
    }
}

private fun dayWeatherLabel(day: DailyWeather, snapshot: WeatherSnapshot, date: LocalDate, now: LocalDateTime): String {
    val normal = weatherLabel(day.weatherCode)
    val snow = rainSnowSummary(snapshot.hourly, date, now) ?: return normal
    return if (snow == "雪の時間あり" && weatherScene(day.weatherCode) in listOf(WeatherScene.SNOW, WeatherScene.SNOW_SHOWER)) normal else snow
}

@Composable
private fun ForecastDayTile(
    title: String,
    date: LocalDate,
    day: DailyWeather?,
    snapshot: WeatherSnapshot,
    now: LocalDateTime,
    modifier: Modifier,
    onClick: (DailyWeather) -> Unit,
) {
    val label = day?.let { dayWeatherLabel(it, snapshot, date, now) } ?: "予報なし"
    val previewCode = when (label) {
        "雨のち雪", "雪のち雨", "雨・雪", "雪の時間あり" -> 73
        else -> day?.weatherCode
    }
    val dayHours = snapshot.hourly.filter { it.time.startsWith(date.toString()) }
    val click = if (day != null) Modifier.clickable(role = Role.Button, onClickLabel = "予報の詳細") { onClick(day) } else Modifier
    Column(
        modifier.glassPanel().then(click).padding(horizontal = 11.dp, vertical = 9.dp),
        verticalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(7.dp),
            verticalArrangement = Arrangement.spacedBy(1.dp),
        ) {
            Text(title, color = RedesignText, fontWeight = FontWeight.Bold, fontSize = 17.sp)
            Text("${HomePresentation.shortDate(date.toString())}（${HomePresentation.weekdayLabel(date.toString())}）",
                color = RedesignMuted, fontSize = 11.sp, modifier = Modifier.padding(top = 4.dp))
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
            ForecastIcon(previewCode, Modifier.size(34.dp))
            Text(label, color = RedesignText, fontSize = 14.sp, fontWeight = FontWeight.SemiBold,
                modifier = Modifier.weight(1f))
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            DayTemperature("最高", day?.maxTemperatureC, RedesignWarm)
            DayTemperature("最低", day?.minTemperatureC, RedesignLow)
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(5.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text("降水 ${day?.maxPrecipitationProbability?.let { "$it%" } ?: "--"}", color = RedesignBlue, fontSize = 11.sp)
            day?.effectivePrecipitationSum(dayHours)?.let { Text(it.mmText(), color = RedesignMuted, fontSize = 11.sp) }
        }
    }
}

@Composable
private fun DayTemperature(label: String, value: Double?, color: Color) {
    Row(horizontalArrangement = Arrangement.spacedBy(3.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(label, color = RedesignMuted, fontSize = 9.sp)
        Text(value.tempText(), color = color, fontWeight = FontWeight.Bold, fontSize = 18.sp)
    }
}

// ---------------------------------------------------------------------------
// 5. Two-week outlook
// ---------------------------------------------------------------------------

@Composable
private fun TwoWeekSection(snapshot: WeatherSnapshot, onClick: (DailyWeather) -> Unit) {
    val days = snapshot.forecastDays().drop(2).take(12)
    if (days.isEmpty()) return
    val periodMin = days.mapNotNull { it.minTemperatureC }.minOrNull()
    val periodMax = days.mapNotNull { it.maxTemperatureC }.maxOrNull()
    SectionCard {
        SectionTitle("この先2週間", trailing = "8日目以降は参考")
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            val stacked = maxWidth < with(LocalDensity.current) { 290.sp.toDp() }
            Column {
                days.forEachIndexed { index, day ->
                    val lowConfidence = index >= 6
                    val rowModifier = if (lowConfidence) Modifier.fillMaxWidth() else Modifier.fillMaxWidth().clickable { onClick(day) }
                    val weekendColor = when (HomePresentation.weekendKind(day.date)) {
                        1 -> RedesignLow
                        2 -> RedesignRed
                        else -> RedesignText
                    }
                    val row = rowModifier.alpha(if (lowConfidence) 0.6f else 1f)
                        .padding(horizontal = 16.dp, vertical = 10.dp)
                    val summary: @Composable () -> Unit = {
                        Column(Modifier.width(with(LocalDensity.current) { 44.sp.toDp() })) {
                            Text(HomePresentation.weekdayLabel(day.date), color = weekendColor, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                            Text(HomePresentation.shortDate(day.date), color = RedesignMuted, fontSize = 10.sp)
                        }
                        ForecastIcon(day.weatherCode, Modifier.padding(end = 10.dp).size(32.dp))
                        Text(
                            if (lowConfidence) "参考" else day.maxPrecipitationProbability?.let { "$it%" } ?: "--",
                            Modifier.width(with(LocalDensity.current) { 40.sp.toDp() }),
                            color = if (lowConfidence) RedesignMuted else RedesignBlue,
                            fontSize = 12.sp,
                        )
                    }
                    val temperatures: @Composable RowScope.() -> Unit = {
                        Text(
                            day.minTemperatureC.tempText(),
                            Modifier.width(with(LocalDensity.current) { 38.sp.toDp() }),
                            color = RedesignLow,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 14.sp,
                            textAlign = TextAlign.End,
                        )
                        TemperatureRangeBar(
                            low = day.minTemperatureC,
                            high = day.maxTemperatureC,
                            periodMin = periodMin,
                            periodMax = periodMax,
                            modifier = Modifier.weight(1f).height(6.dp).padding(horizontal = 10.dp),
                        )
                        Text(
                            day.maxTemperatureC.tempText(),
                            Modifier.width(with(LocalDensity.current) { 38.sp.toDp() }),
                            color = RedesignWarm,
                            fontWeight = FontWeight.Bold,
                            fontSize = 14.sp,
                        )
                    }
                    if (stacked) {
                        Column(row) {
                            Row(verticalAlignment = Alignment.CenterVertically) { summary() }
                            Row(verticalAlignment = Alignment.CenterVertically, content = temperatures)
                        }
                    } else {
                        Row(row, verticalAlignment = Alignment.CenterVertically) {
                            summary()
                            temperatures()
                        }
                    }
                    if (index != days.lastIndex) {
                        HorizontalDivider(Modifier.padding(horizontal = 16.dp), color = RedesignDivider)
                    }
                }
            }
        }
    }
}

@Composable
private fun TemperatureRangeBar(low: Double?, high: Double?, periodMin: Double?, periodMax: Double?, modifier: Modifier) {
    Canvas(modifier) {
        val radius = CornerRadius(size.height / 2f, size.height / 2f)
        drawRoundRect(RedesignTrack, cornerRadius = radius)
        if (low == null || high == null || periodMin == null || periodMax == null) return@Canvas
        val start = HomePresentation.rangeFraction(low, periodMin, periodMax) * size.width
        val end = HomePresentation.rangeFraction(high, periodMin, periodMax) * size.width
        val width = (end - start).coerceAtLeast(size.height)
        drawRoundRect(
            brush = Brush.horizontalGradient(listOf(RedesignLow, RedesignWarm), startX = start, endX = start + width),
            topLeft = Offset(start.coerceAtMost(size.width - width), 0f),
            size = Size(width, size.height),
            cornerRadius = radius,
        )
    }
}

// ---------------------------------------------------------------------------
// 6. Humidity / wind / pressure
// ---------------------------------------------------------------------------

@Composable
private fun MetricsSection(snapshot: WeatherSnapshot) {
    val current = snapshot.current
    AdaptiveTiles { tile ->
        MetricTile(
            symbol = MetricSymbol.HUMIDITY,
            label = "湿度",
            value = current.humidityPercent?.let { "$it%" } ?: "--",
            detail = "相対湿度",
            modifier = tile,
        )
        MetricTile(
            symbol = MetricSymbol.WIND,
            label = "風",
            value = current.windSpeedKmh?.let { "${formatNumber(it / 3.6)}m/s" } ?: "--",
            detail = HomePresentation.windDirectionLabel(current.windDirectionDeg)?.let { "${it}の風" } ?: "風向 --",
            modifier = tile,
        )
        MetricTile(
            symbol = MetricSymbol.PRESSURE,
            label = "気圧",
            value = current.pressureHpa?.roundToInt()?.let { "$it" } ?: "--",
            detail = "hPa（海面）",
            modifier = tile,
        )
    }
}

@Composable
private fun MetricTile(symbol: MetricSymbol, label: String, value: String, detail: String, modifier: Modifier) {
    Column(
        modifier
            .glassPanel()
            .padding(horizontal = 10.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            MetricIcon(symbol, Modifier.size(23.dp))
            Spacer(Modifier.width(4.dp))
            Text(label, color = RedesignMuted, fontSize = 12.sp)
        }
        Text(value, color = RedesignText, fontWeight = FontWeight.SemiBold, fontSize = 18.sp)
        Text(detail, color = RedesignMuted, fontSize = 10.sp)
    }
}

// ---------------------------------------------------------------------------
// 7. Data sources
// ---------------------------------------------------------------------------

@Composable
private fun SourcesSection(snapshot: WeatherSnapshot, state: WeatherUiState, nowMillis: Long) {
    SectionCard(Modifier) {
        SectionTitle("データについて")
        Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            if (snapshot.location.hasRainRadar()) {
                val reading = state.readingForSelectedLocation()
                SourceRow("雨雲レーダー実況", reading?.statusText(nowMillis) ?: radarStatusWithoutReading(state))
                SourceRow(
                    "1時間以内の雨",
                    when {
                        snapshot.freshRadarNowcast() == null -> "ナウキャスト取得失敗・予報モデルで判断"
                        snapshot.location.isInJapan() -> "気象庁 高解像度降水ナウキャスト（5分ごと）"
                        else -> "ドイツ気象局 レーダー予測（5分ごと）"
                    },
                )
                if (!snapshot.location.isInJapan()) SourceRow("雨の実測", "ドイツ気象局（DWD）/ Bright Sky")
            } else {
                SourceRow("雨の実測", "この地域はレーダー対象外・予報モデルで判断")
            }
            SourceRow("現在の気温", temperatureSourceDetail(snapshot))
            SourceRow("予報", snapshot.forecastSource)
            if (snapshot.location.isInJapan()) SourceRow("地図", "© OpenStreetMap contributors / 雨雲: 気象庁")
            SourceRow(
                "最終更新",
                Instant.ofEpochMilli(snapshot.updatedAtMillis).atZone(snapshot.forecastZoneId()).format(DateTimeFormatter.ofPattern("M/d H:mm")),
            )
        }
    }
}

@Composable
private fun SourceRow(title: String, detail: String) {
    Row(verticalAlignment = Alignment.Top) {
        Text(title, Modifier.width(92.dp), color = RedesignMuted, fontSize = 11.sp)
        Text(detail, Modifier.weight(1f), color = RedesignText, fontSize = 11.sp)
    }
}

@Composable
private fun RedesignLocationDialog(
    state: WeatherUiState,
    onDismiss: () -> Unit,
    onSearchLocations: (String) -> Unit,
    onSelectLocation: (WeatherLocation) -> Unit,
    onMoveLocation: (WeatherLocation, Int) -> Unit,
    onDeleteLocation: (WeatherLocation) -> Unit,
    onUseDeviceLocation: () -> Unit,
) {
    var query by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("地点") },
        text = {
            LazyColumn(Modifier.heightIn(max = 520.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                item {
                    OutlinedTextField(
                        value = query,
                        onValueChange = { query = it },
                        label = { Text("都市を検索") },
                        placeholder = { Text("Heidelberg, Berlin, 東京") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                        trailingIcon = {
                            FilledIconButton(onClick = { onSearchLocations(query) }, modifier = Modifier.size(38.dp)) {
                                Icon(Icons.Outlined.Search, "検索")
                            }
                        },
                    )
                }
                if (state.isSearchingLocation) item { CircularProgressIndicator(Modifier.size(22.dp)) }
                state.locationSearchMessage?.let { item { Text(it, color = RedesignMuted, fontSize = 11.sp) } }
                items(state.searchResults.take(8)) { location ->
                    Row(
                        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(RedesignSoftBlue).clickable { onSelectLocation(location) }.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        location.flagEmoji()?.let { flag ->
                            Text(flag, fontSize = 18.sp)
                            Spacer(Modifier.width(10.dp))
                        }
                        Text(location.displayWithRegion(), color = RedesignText)
                    }
                }
                item { HorizontalDivider() }
                item {
                    val context = LocalContext.current
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        TextButton(onClick = onUseDeviceLocation) { Text("現在地を使う") }
                        TextButton(onClick = { context.startActivity(Intent(context, WidgetConfigActivity::class.java)) }) {
                            Text("ウィジェット設定")
                        }
                    }
                }
                items(state.savedLocations) { location ->
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Row(Modifier.weight(1f).clickable { onSelectLocation(location) }, verticalAlignment = Alignment.CenterVertically) {
                            location.flagEmoji()?.let { flag ->
                                Text(flag, fontSize = 16.sp)
                                Spacer(Modifier.width(8.dp))
                            }
                            Text(location.displayWithRegion(), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        TextButton(onClick = { onMoveLocation(location, -1) }) { Text("↑") }
                        TextButton(onClick = { onMoveLocation(location, 1) }) { Text("↓") }
                        TextButton(onClick = { onDeleteLocation(location) }) { Text("削除") }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("閉じる") } },
    )
}

@Composable
private fun RedesignSettingsDialog(
    settings: NotificationSettings,
    appVersionName: String,
    isCheckingUpdate: Boolean,
    updateCheckMessage: String?,
    onCheckUpdate: () -> Unit,
    onDismiss: () -> Unit,
    onSave: (NotificationSettings) -> Unit,
) {
    var draft by remember(settings) { mutableStateOf(settings) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("設定") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                SettingSwitch("雨の接近通知", draft.rainNotificationsEnabled) { draft = draft.copy(rainNotificationsEnabled = it) }
                SettingSwitch("重要な気象情報", draft.disasterNotificationsEnabled) { draft = draft.copy(disasterNotificationsEnabled = it) }
                HorizontalDivider()
                Text("雨の通知条件", color = RedesignMuted, fontSize = 11.sp)
                Text("${draft.rainLookAheadHours}時間以内 / ${draft.rainProbabilityThreshold}%以上 / ${formatNumber(draft.rainAmountThresholdMm)}mm以上", fontSize = 13.sp)
                Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                    TextButton(onClick = { draft = draft.copy(rainLookAheadHours = (draft.rainLookAheadHours - 1).coerceAtLeast(1)) }) { Text("時間−") }
                    TextButton(onClick = { draft = draft.copy(rainLookAheadHours = (draft.rainLookAheadHours + 1).coerceAtMost(12)) }) { Text("時間＋") }
                    TextButton(onClick = { draft = draft.copy(rainProbabilityThreshold = (draft.rainProbabilityThreshold + 10).coerceAtMost(100)) }) { Text("確率＋") }
                }
                HorizontalDivider()
                Text("v$appVersionName", color = RedesignMuted, fontSize = 11.sp)
                OutlinedButton(onClick = onCheckUpdate, enabled = !isCheckingUpdate) {
                    Text(if (isCheckingUpdate) "確認中" else "アップデートを確認")
                }
                updateCheckMessage?.let { Text(it, color = RedesignBlue, fontSize = 11.sp) }
            }
        },
        confirmButton = { TextButton(onClick = { onSave(draft) }) { Text("保存") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("閉じる") } },
    )
}

@Composable
private fun SettingSwitch(label: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
        Text(label, color = RedesignText, fontWeight = FontWeight.Medium)
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

/** "0:00" is ambiguous in a 24h strip; show the date there instead. */
private fun hourLabel(value: String): String = runCatching {
    val time = LocalDateTime.parse(value)
    if (time.hour == 0) time.format(DateTimeFormatter.ofPattern("M/d")) else time.format(DateTimeFormatter.ofPattern("H:mm"))
}.getOrElse { value.takeLast(5) }

private fun radarClockText(millis: Long, snapshot: WeatherSnapshot): String =
    Instant.ofEpochMilli(millis).atZone(snapshot.forecastZoneId()).format(DateTimeFormatter.ofPattern("H:mm"))

private fun temperatureSourceText(snapshot: WeatherSnapshot): String {
    val source = snapshot.currentTemperatureSource
    val time = source.dataTimeMillis?.let { radarClockText(it, snapshot) }
    return when {
        source.hasFreshObservation() -> "アメダス${source.stationName.orEmpty()} ${time.orEmpty()}観測"
        source.kind == CurrentTemperatureKind.OBSERVATION -> "前回観測 ${time.orEmpty()}（最新観測なし）"
        else -> "予報モデル推定（${source.modelCount.coerceAtLeast(1)}モデル）"
    }.trim()
}

private fun temperatureSourceDetail(snapshot: WeatherSnapshot): String {
    val source = snapshot.currentTemperatureSource
    val distance = source.distanceKm?.let { " ・ ${formatNumber(it)}km先" }.orEmpty()
    return when (source.kind) {
        CurrentTemperatureKind.OBSERVATION -> "${temperatureSourceText(snapshot)}$distance"
        CurrentTemperatureKind.MODEL_ESTIMATE -> if (snapshot.location.isInJapan()) {
            "${source.provider}（10km以内・標高差100m以内の観測所なし・推定値）"
        } else {
            "${source.provider}（予報モデルの推定値・観測値の補正は日本の地点のみ）"
        }
    }
}

private fun freshnessText(value: Long?): String {
    if (value == null) return "--"
    val minutes = ((System.currentTimeMillis() - value).coerceAtLeast(0L) / 60_000L)
    return when {
        minutes < 1 -> "たった今"
        minutes < 60 -> "${minutes}分前"
        else -> "${minutes / 60}時間前"
    }
}

private fun formatNumber(value: Double): String = if (abs(value - value.roundToInt()) < 0.05) {
    value.roundToInt().toString()
} else {
    String.format(Locale.US, "%.1f", value)
}

private fun Double?.tempText(): String = this?.roundToInt()?.let { "$it°" } ?: "--°"
private fun Double?.mmText(): String = this?.let { "${formatNumber(it)}mm" } ?: "--mm"

internal fun hourlyAmountLabel(mm: Double?): String = when {
    mm == null || !mm.isFinite() || mm < 0 -> "--"
    mm == 0.0 -> "0mm"
    mm < 0.1 -> "<0.1mm"
    mm >= 100 -> "${mm.roundToInt()}mm"
    else -> String.format(Locale.US, "%.1fmm", mm)
}
