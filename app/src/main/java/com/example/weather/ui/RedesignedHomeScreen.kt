package com.example.weather.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.MyLocation
import androidx.compose.material.icons.outlined.Refresh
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
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Snackbar
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.weather.WeatherUiState
import com.example.weather.data.model.CurrentTemperatureKind
import com.example.weather.data.model.DailyWeather
import com.example.weather.data.model.NotificationSettings
import com.example.weather.data.model.PrecipitationSource
import com.example.weather.data.model.RadarNowcast
import com.example.weather.data.model.RadarPrecipitation
import com.example.weather.data.model.RainDisplay
import com.example.weather.data.model.WeatherLocation
import com.example.weather.data.model.WeatherSnapshot
import com.example.weather.data.model.appliesTo
import com.example.weather.data.model.effectiveCurrentWeatherCode
import com.example.weather.data.model.effectiveCurrentWeatherLabel
import com.example.weather.data.model.effectivePrecipitationSum
import com.example.weather.data.model.forecastDays
import com.example.weather.data.model.forecastZoneId
import com.example.weather.data.model.freshRadarNowcast
import com.example.weather.data.model.freshRadarPrecipitation
import com.example.weather.data.model.hasFreshObservation
import com.example.weather.data.model.intensityLabel
import com.example.weather.data.model.isDeviceLocation
import com.example.weather.data.model.isInJapan
import com.example.weather.data.model.isRaining
import com.example.weather.data.model.nextExpectedPrecipitation
import com.example.weather.data.model.outlook
import com.example.weather.data.model.radarObservationStatus
import com.example.weather.data.model.rainDisplay
import com.example.weather.data.model.sameSavedPlaceAs
import com.example.weather.data.model.shortName
import com.example.weather.data.model.weatherIcon
import com.example.weather.data.model.weatherLabel
import java.time.Instant
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

private val RedesignBlue = Color(0xFF5BA2FF)
private val RedesignText = Color(0xFFF2F7FC)
private val RedesignMuted = Color(0xFFC0D2E4)
private val RedesignCard = Color(0xFF121A24)
private val RedesignChip = Color(0xFF1A2737)
private val RedesignSoftBlue = Color(0xFF17283B)
private val RedesignGreen = Color(0xFF55D58A)
private val RedesignPurple = Color(0xFFA99BFF)
private val RedesignRed = Color(0xFFFF7D70)
private val RedesignWarm = Color(0xFFFFB86B)
private val RedesignLow = Color(0xFF8FB5FF)
private val RedesignGray = Color(0xFFB4C2D0)
private val RedesignTrack = Color(0xFF223042)
private val RedesignDivider = Color(0xFF1F2B3A)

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
    var selectedDay by remember { mutableStateOf<DailyWeather?>(null) }
    val snapshot = state.snapshot

    // targetSdk 35+ is always edge-to-edge: keep content clear of the status bar,
    // display cutout and gesture/navigation bar.
    val navigationBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val nowMillis = System.currentTimeMillis()
    val live = weatherScene(snapshot?.effectiveCurrentWeatherCode(nowMillis))
    val listState = rememberLazyListState()
    WeatherStage(live) { openPreview ->
        LazyColumn(
            state = listState,
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal)),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 28.dp + navigationBottom),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            item {
                RedesignHeader(
                    state = state,
                    onRefresh = onRefresh,
                    onUseDeviceLocation = onUseDeviceLocation,
                    onSelectLocation = onSelectLocation,
                    onLocations = { showLocations = true },
                    onSettings = { showSettings = true },
                )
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
                    Box(Modifier.fillMaxWidth().height(300.dp), contentAlignment = Alignment.Center) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            CircularProgressIndicator(color = RedesignBlue)
                            Spacer(Modifier.height(14.dp))
                            Text("天気を取得しています", color = RedesignMuted)
                        }
                    }
                }
            } else {
                state.disasterSummary
                    ?.takeIf { it.appliesTo(state.selectedLocation) && it.hasImportantInfo }
                    ?.let { disaster ->
                        item {
                            Card(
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

                item { HeroSection(snapshot, nowMillis, openPreview) }
                item { HourlySection(snapshot) }
                item { TodayTomorrowSection(snapshot) { selectedDay = it } }
                // Rain radar sits between today/tomorrow and the 2-week outlook, and only
                // earns its space when rain is falling or due within 3 hours.
                if (snapshot.rainDisplay().showRadar) item { RadarSection(snapshot) }
                item { TwoWeekSection(snapshot) { selectedDay = it } }
                item { MetricsSection(snapshot) }
                item { SourcesSection(snapshot) }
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
                    Text("${weatherIcon(day.weatherCode)} ${weatherLabel(day.weatherCode)}", fontSize = 22.sp, fontWeight = FontWeight.Bold)
                    Text("最高 ${day.maxTemperatureC.tempText()} / 最低 ${day.minTemperatureC.tempText()}")
                    Text("降水確率 ${day.maxPrecipitationProbability?.let { "$it%" } ?: "--"} / 雨量 ${day.precipitationSumMm.mmText()}")
                }
            },
            confirmButton = { TextButton(onClick = { selectedDay = null }) { Text("閉じる") } },
        )
    }
}

@Composable
private fun RedesignHeader(
    state: WeatherUiState,
    onRefresh: () -> Unit,
    onUseDeviceLocation: () -> Unit,
    onSelectLocation: (WeatherLocation) -> Unit,
    onLocations: () -> Unit,
    onSettings: () -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (state.selectedLocation.isDeviceLocation()) {
                        Icon(Icons.Outlined.MyLocation, "現在地", tint = RedesignBlue, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(5.dp))
                    }
                    Text(
                        rememberDisplayPlaceName(state.selectedLocation),
                        color = RedesignText,
                        fontWeight = FontWeight.Bold,
                        fontSize = 24.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Text(
                    if (state.isRefreshing) "更新中…" else "更新 ${freshnessText(state.snapshot?.updatedAtMillis)}",
                    color = RedesignMuted,
                    fontSize = 12.sp,
                )
            }
            HeaderButton(onUseDeviceLocation) { Icon(Icons.Outlined.MyLocation, "現在地に切り替え") }
            HeaderButton(onRefresh, enabled = !state.isRefreshing) {
                if (state.isRefreshing) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp, color = RedesignBlue)
                else Icon(Icons.Outlined.Refresh, "更新")
            }
            HeaderButton(onSettings) { Icon(Icons.Outlined.Settings, "設定") }
            HeaderButton(onLocations) { Icon(Icons.Outlined.Add, "地点を追加・管理") }
        }

        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(state.savedLocations) { location ->
                val selected = location.sameSavedPlaceAs(state.selectedLocation)
                Row(
                    Modifier
                        .widthIn(max = 160.dp)
                        .height(36.dp)
                        .clip(RoundedCornerShape(18.dp))
                        .background(if (selected) RedesignBlue else RedesignChip)
                        .clickable { onSelectLocation(location) }
                        .padding(horizontal = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (location.isDeviceLocation()) {
                        Icon(
                            Icons.Outlined.MyLocation,
                            null,
                            tint = if (selected) Color.White else RedesignBlue,
                            modifier = Modifier.size(14.dp),
                        )
                        Spacer(Modifier.width(5.dp))
                    }
                    Text(
                        location.shortName(),
                        color = if (selected) Color.White else RedesignText,
                        fontSize = 13.sp,
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

@Composable
private fun HeaderButton(onClick: () -> Unit, enabled: Boolean = true, content: @Composable () -> Unit) {
    FilledIconButton(
        onClick = onClick,
        enabled = enabled,
        modifier = Modifier.size(44.dp),
        colors = IconButtonDefaults.filledIconButtonColors(
            containerColor = Color.Transparent,
            contentColor = RedesignText,
            disabledContainerColor = Color.Transparent,
            disabledContentColor = RedesignMuted,
        ),
        content = content,
    )
}

// ---------------------------------------------------------------------------
// Shared section chrome
// ---------------------------------------------------------------------------

@Composable
private fun SectionCard(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Column(
        modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(24.dp))
            .background(RedesignCard.copy(alpha = 0.64f))
            .padding(vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        content = content,
    )
}

@Composable
private fun SectionTitle(title: String, subtitle: String? = null, trailing: String? = null) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp),
        verticalAlignment = Alignment.Bottom,
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, color = RedesignText, fontWeight = FontWeight.Bold, fontSize = 15.sp)
            subtitle?.let { Text(it, color = RedesignMuted, fontSize = 11.sp) }
        }
        trailing?.let { Text(it, color = RedesignMuted, fontSize = 11.sp) }
    }
}

// ---------------------------------------------------------------------------
// 1. Current conditions + rain
// ---------------------------------------------------------------------------

@Composable
private fun HeroSection(snapshot: WeatherSnapshot, nowMillis: Long, openPreview: () -> Unit) {
    val today = snapshot.forecastDays().firstOrNull()
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(28.dp))
            .background(Brush.verticalGradient(listOf(Color(0x8C17375D), Color(0xB30F2138))))
            .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Row(verticalAlignment = Alignment.Top) {
            Column(Modifier.weight(1f)) {
                Text(
                    snapshot.current.temperatureC?.roundToInt()?.let { "$it°" } ?: "--°",
                    color = RedesignText,
                    fontSize = 88.sp,
                    fontWeight = FontWeight.Light,
                    lineHeight = 92.sp,
                )
                Text(
                    "体感 ${snapshot.current.apparentTemperatureC.tempText()}",
                    color = RedesignText.copy(alpha = 0.9f),
                    fontSize = 14.sp,
                )
            }
            Column(horizontalAlignment = Alignment.End) {
                TextButton(onClick = openPreview) {
                    Text("天気プレビュー", color = RedesignText, fontSize = 13.sp)
                }
                Text(
                    snapshot.effectiveCurrentWeatherLabel(nowMillis),
                    color = RedesignText,
                    fontSize = 17.sp,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.End,
                )
                today?.let {
                    Spacer(Modifier.height(4.dp))
                    Row {
                        Text("最高 ", color = RedesignMuted, fontSize = 13.sp)
                        Text(it.maxTemperatureC.tempText(), color = RedesignWarm, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                        Text("  最低 ", color = RedesignMuted, fontSize = 13.sp)
                        Text(it.minTemperatureC.tempText(), color = RedesignLow, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
        Text(
            temperatureSourceText(snapshot),
            color = RedesignMuted,
            fontSize = 11.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        RainPanel(snapshot, nowMillis, snapshot.rainDisplay(nowMillis))
    }
}

@Composable
private fun RainPanel(snapshot: WeatherSnapshot, nowMillis: Long, display: RainDisplay) {
    if (!display.showPanel) return
    val radar = snapshot.freshRadarPrecipitation(nowMillis)
    val nowcast = snapshot.freshRadarNowcast(nowMillis)
    val nextRain = display.nextRain

    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(Color(0xFF0A1626).copy(alpha = 0.55f))
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (display.showNow) {
            val radarRaining = radar?.isRaining() == true
            RainRow(
                badge = "☔",
                badgeColor = RedesignRed,
                title = if (radarRaining) "いま ${radar!!.intensityLabel()}" else "いま 雨（予報）",
                detail = if (radarRaining) {
                    "気象庁レーダー ${radarClockText(radar!!.observedAtMillis, snapshot)}観測 ・ " +
                        "${formatNumber(radar.intensityLowerBoundMmPerHour)}mm/h以上"
                } else {
                    "実況レーダーなし・予報モデルの値"
                },
            )
        }

        if (display.showNowcastStrip) nowcast?.let { NowcastStrip(it, snapshot, nowMillis) }

        if (nextRain != null && !nextRain.isCurrent) {
            RainRow(
                badge = "☂",
                badgeColor = RedesignPurple,
                title = if (nextRain.source == PrecipitationSource.NOWCAST) {
                    "${clockText(nextRain.time)}ごろ ${RadarPrecipitation(nextRain.amountMm, 0L).intensityLabel()}が降り出す見込み"
                } else {
                    "${clockText(nextRain.time)}ごろ ${rainLabel(nextRain.amountMm)}の可能性"
                },
                detail = if (nextRain.source == PrecipitationSource.NOWCAST) {
                    "気象庁ナウキャスト予測 ・ ${formatNumber(nextRain.amountMm)}mm/h以上"
                } else {
                    buildString {
                        nextRain.probability?.let { append("降水確率 $it% ・ ") }
                        append("${formatNumber(nextRain.amountMm)}mm（予報モデル）")
                    }
                },
            )
        }
    }
}

@Composable
private fun RainRow(badge: String, badgeColor: Color, title: String, detail: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            Modifier.size(34.dp).clip(CircleShape).background(badgeColor.copy(alpha = 0.16f)),
            contentAlignment = Alignment.Center,
        ) {
            Text(badge, color = badgeColor, fontWeight = FontWeight.Bold, fontSize = 16.sp)
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(title, color = RedesignText, fontWeight = FontWeight.Bold, fontSize = 15.sp)
            Text(detail, color = RedesignMuted, fontSize = 11.sp, maxLines = 2)
        }
    }
}

/** Next 60 minutes from JMA's nowcast: one bar per 5-minute step, real values only. */
@Composable
private fun NowcastStrip(nowcast: RadarNowcast, snapshot: WeatherSnapshot, nowMillis: Long) {
    val steps = nowcast.steps
        .filter { it.validAtMillis > nowMillis }
        .sortedBy { it.validAtMillis }
        .take(12)
    if (steps.isEmpty()) return
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text("この先1時間の雨（気象庁ナウキャスト）", color = RedesignMuted, fontSize = 11.sp)
        Row(
            Modifier.fillMaxWidth().height(34.dp),
            horizontalArrangement = Arrangement.spacedBy(3.dp),
            verticalAlignment = Alignment.Bottom,
        ) {
            steps.forEach { step ->
                val intensity = step.intensityLowerBoundMmPerHour
                val fraction = HomePresentation.nowcastBarFraction(intensity)
                val (barHeight, barColor) = when {
                    intensity == null -> 34.dp to RedesignGray.copy(alpha = 0.18f)
                    fraction == 0f -> 3.dp to RedesignGray.copy(alpha = 0.35f)
                    else -> (34.dp * fraction) to RedesignBlue
                }
                Box(
                    Modifier
                        .weight(1f)
                        .height(barHeight)
                        .clip(RoundedCornerShape(3.dp))
                        .background(barColor),
                )
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(radarClockText(steps.first().validAtMillis, snapshot), color = RedesignMuted, fontSize = 10.sp)
            if (steps.any { it.intensityLowerBoundMmPerHour == null }) {
                Text("灰色 = 取得できなかった時間", color = RedesignMuted, fontSize = 10.sp)
            }
            Text(radarClockText(steps.last().validAtMillis, snapshot), color = RedesignMuted, fontSize = 10.sp)
        }
    }
}

// ---------------------------------------------------------------------------
// 2. Rain radar
// ---------------------------------------------------------------------------

@Composable
private fun RadarSection(snapshot: WeatherSnapshot) {
    SectionCard {
        SectionTitle(
            title = "雨雲レーダー",
            subtitle = "${rememberDisplayPlaceName(snapshot.location)}周辺・気象庁の実況（5分ごと）",
        )
        RadarPreview(
            location = snapshot.location,
            refreshKey = snapshot.updatedAtMillis,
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

private val HourCellWidth = 56.dp

@Composable
private fun HourlySection(snapshot: WeatherSnapshot) {
    val zone = snapshot.forecastZoneId()
    val hourStart = LocalDateTime.now(zone).withMinute(0).withSecond(0).withNano(0)
    val hours = snapshot.hourly
        .filter { hour -> runCatching { !LocalDateTime.parse(hour.time).isBefore(hourStart) }.getOrDefault(false) }
        .take(24)
        .mapIndexed { index, hour ->
            // The first column is "now": show the same observed values as the hero
            // (AMeDAS temperature, radar-corrected weather), not the top-of-hour forecast.
            if (index == 0) {
                hour.copy(
                    temperatureC = snapshot.current.temperatureC ?: hour.temperatureC,
                    weatherCode = snapshot.effectiveCurrentWeatherCode() ?: hour.weatherCode,
                )
            } else {
                hour
            }
        }
    SectionCard {
        SectionTitle("1時間ごとの予報", trailing = "気温・降水確率")
        if (hours.isEmpty()) {
            Text("時間予報を取得できません", Modifier.padding(horizontal = 16.dp), color = RedesignMuted)
            return@SectionCard
        }
        Column(
            Modifier
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 8.dp),
        ) {
            Row {
                hours.forEachIndexed { index, hour ->
                    Column(
                        Modifier.width(HourCellWidth),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Text(
                            if (index == 0) "今" else hourLabel(hour.time),
                            color = if (index == 0) RedesignBlue else RedesignMuted,
                            fontSize = 12.sp,
                            fontWeight = if (index == 0) FontWeight.Bold else FontWeight.Normal,
                        )
                        Text(weatherIcon(hour.weatherCode), fontSize = 24.sp)
                    }
                }
            }
            TemperatureGraph(
                values = hours.map { it.temperatureC },
                modifier = Modifier.width(HourCellWidth * hours.size).height(76.dp),
            )
            Row {
                hours.forEach { hour ->
                    Text(
                        HomePresentation.hourlyProbabilityLabel(hour.precipitationProbability),
                        Modifier.width(HourCellWidth),
                        color = RedesignBlue,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Medium,
                        textAlign = TextAlign.Center,
                    )
                }
            }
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
        val cell = HourCellWidth.toPx()
        val top = 24.dp.toPx()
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
                previous?.let { drawLine(RedesignWarm, it, point, 2.5.dp.toPx(), cap = StrokeCap.Round) }
                previous = point
            }
        }
        values.forEachIndexed { index, value ->
            if (value != null) {
                val point = pointAt(index, value)
                drawCircle(RedesignWarm, radius = 3.5.dp.toPx(), center = point)
                drawCircle(RedesignCard, radius = 1.6.dp.toPx(), center = point)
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
private fun TodayTomorrowSection(snapshot: WeatherSnapshot, onClick: (DailyWeather) -> Unit) {
    val days = snapshot.forecastDays().take(2)
    if (days.isEmpty()) return
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        days.forEachIndexed { index, day ->
            val dayHours = snapshot.hourly.filter { it.time.startsWith(day.date) }
            Column(
                Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(24.dp))
                    .background(RedesignCard.copy(alpha = 0.64f))
                    .clickable { onClick(day) }
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(if (index == 0) "今日" else "明日", color = RedesignText, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                        Text(
                            "${HomePresentation.shortDate(day.date)}（${HomePresentation.weekdayLabel(day.date)}）",
                            color = RedesignMuted,
                            fontSize = 11.sp,
                        )
                    }
                    Text(weatherIcon(day.weatherCode), fontSize = 32.sp)
                }
                Text(weatherLabel(day.weatherCode), color = RedesignMuted, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Row(verticalAlignment = Alignment.Bottom) {
                    Text(day.maxTemperatureC.tempText(), color = RedesignWarm, fontWeight = FontWeight.Bold, fontSize = 26.sp)
                    Text(" / ", color = RedesignMuted, fontSize = 14.sp)
                    Text(day.minTemperatureC.tempText(), color = RedesignLow, fontWeight = FontWeight.Bold, fontSize = 18.sp)
                }
                Text(
                    "降水 ${day.maxPrecipitationProbability?.let { "$it%" } ?: "--"} ・ ${day.effectivePrecipitationSum(dayHours).mmText()}",
                    color = RedesignBlue,
                    fontSize = 12.sp,
                )
            }
        }
        if (days.size == 1) Spacer(Modifier.weight(1f))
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
        Column {
            days.forEachIndexed { index, day ->
                val lowConfidence = index >= 6
                val rowModifier = if (lowConfidence) Modifier.fillMaxWidth() else Modifier.fillMaxWidth().clickable { onClick(day) }
                val weekendColor = when (HomePresentation.weekendKind(day.date)) {
                    1 -> RedesignLow
                    2 -> RedesignRed
                    else -> RedesignText
                }
                Row(
                    rowModifier.alpha(if (lowConfidence) 0.6f else 1f).padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.width(44.dp)) {
                        Text(HomePresentation.weekdayLabel(day.date), color = weekendColor, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                        Text(HomePresentation.shortDate(day.date), color = RedesignMuted, fontSize = 10.sp)
                    }
                    Text(weatherIcon(day.weatherCode), Modifier.width(36.dp), fontSize = 22.sp)
                    Text(
                        if (lowConfidence) "参考" else day.maxPrecipitationProbability?.let { "$it%" } ?: "--",
                        Modifier.width(40.dp),
                        color = if (lowConfidence) RedesignMuted else RedesignBlue,
                        fontSize = 12.sp,
                    )
                    Text(
                        day.minTemperatureC.tempText(),
                        Modifier.width(36.dp),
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
                        Modifier.width(36.dp),
                        color = RedesignWarm,
                        fontWeight = FontWeight.Bold,
                        fontSize = 14.sp,
                    )
                }
                if (index != days.lastIndex) {
                    HorizontalDivider(Modifier.padding(horizontal = 16.dp), color = RedesignDivider)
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
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        MetricTile(
            label = "湿度",
            value = current.humidityPercent?.let { "$it%" } ?: "--",
            detail = "相対湿度",
            modifier = Modifier.weight(1f),
        )
        MetricTile(
            label = "風",
            value = current.windSpeedKmh?.let { "${formatNumber(it / 3.6)}m/s" } ?: "--",
            detail = HomePresentation.windDirectionLabel(current.windDirectionDeg)?.let { "${it}の風" } ?: "風向 --",
            modifier = Modifier.weight(1f),
        )
        MetricTile(
            label = "気圧",
            value = current.pressureHpa?.roundToInt()?.let { "$it" } ?: "--",
            detail = "hPa（海面）",
            modifier = Modifier.weight(1f),
        )
    }
}

@Composable
private fun MetricTile(label: String, value: String, detail: String, modifier: Modifier) {
    Column(
        modifier
            .clip(RoundedCornerShape(20.dp))
            .background(RedesignCard.copy(alpha = 0.64f))
            .padding(horizontal = 14.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Text(label, color = RedesignMuted, fontSize = 12.sp)
        Text(value, color = RedesignText, fontWeight = FontWeight.Bold, fontSize = 20.sp, maxLines = 1)
        Text(detail, color = RedesignMuted, fontSize = 10.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

// ---------------------------------------------------------------------------
// 7. Data sources
// ---------------------------------------------------------------------------

@Composable
private fun SourcesSection(snapshot: WeatherSnapshot) {
    SectionCard(Modifier) {
        SectionTitle("データについて")
        Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            SourceRow("現在の雨", snapshot.radarObservationStatus().removePrefix("現在降雨: "))
            if (snapshot.location.isInJapan()) {
                SourceRow(
                    "1時間以内の雨",
                    if (snapshot.freshRadarNowcast() != null) "気象庁 高解像度降水ナウキャスト（5分ごと）" else "ナウキャスト取得失敗・予報モデルで判断",
                )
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
                if (state.isSearchingLocation) item { CircularProgressIndicator(Modifier.size(20.dp)) }
                state.locationSearchMessage?.let { item { Text(it, color = RedesignMuted, fontSize = 11.sp) } }
                items(state.searchResults.take(8)) { location ->
                    Text(
                        location.name,
                        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(RedesignSoftBlue).clickable { onSelectLocation(location) }.padding(12.dp),
                        color = RedesignText,
                    )
                }
                item { HorizontalDivider() }
                item { TextButton(onClick = onUseDeviceLocation) { Text("現在地を使う") } }
                items(state.savedLocations) { location ->
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text(location.name, Modifier.weight(1f).clickable { onSelectLocation(location) }, maxLines = 1, overflow = TextOverflow.Ellipsis)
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

private fun clockText(value: String): String = runCatching {
    LocalDateTime.parse(value).format(DateTimeFormatter.ofPattern("H:mm"))
}.getOrElse { value.takeLast(5) }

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
        CurrentTemperatureKind.MODEL_ESTIMATE -> "${source.provider}（10km以内・標高差100m以内の観測所なし・推定値）"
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

private fun rainLabel(amountMm: Double): String = when {
    amountMm >= 10.0 -> "強い雨"
    amountMm >= 1.0 -> "雨"
    else -> "弱い雨"
}

private fun formatNumber(value: Double): String = if (abs(value - value.roundToInt()) < 0.05) {
    value.roundToInt().toString()
} else {
    String.format(Locale.US, "%.1f", value)
}

private fun Double?.tempText(): String = this?.roundToInt()?.let { "$it°" } ?: "--°"
private fun Double?.mmText(): String = this?.let { "${formatNumber(it)}mm" } ?: "--mm"
