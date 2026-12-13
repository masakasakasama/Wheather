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
import androidx.compose.material.icons.outlined.ExpandMore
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
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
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
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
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
import com.example.weather.data.model.radarObservationStatus
import com.example.weather.data.model.rainDisplay
import com.example.weather.data.model.sameSavedPlaceAs
import com.example.weather.data.model.shortName
import com.example.weather.data.model.weatherLabel
import java.time.Instant
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlinx.coroutines.delay

private val RedesignBlue = Color(0xFF9EDFFF)
private val RedesignText = Color(0xFFF2F7FC)
private val RedesignMuted = Color(0xFFC0D2E4)
private val RedesignSoftBlue = Color(0xFF17283B)
private val RedesignRed = Color(0xFFFF7D70)
private val RedesignWarm = Color(0xFFFFD1AF)
private val RedesignLow = Color(0xFFACD9FF)
private val RedesignGray = Color(0xFFB4C2D0)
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
    var selectedDay by remember { mutableStateOf<DailyWeather?>(null) }
    val snapshot = state.snapshot

    // targetSdk 35+ is always edge-to-edge: keep content clear of the status bar,
    // display cutout and gesture/navigation bar.
    val navigationBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val nowMillis = System.currentTimeMillis()
    val live = weatherScene(snapshot?.effectiveCurrentWeatherCode(nowMillis))
    val listState = rememberLazyListState()
    val swipeOffset = rememberLocationSwipeOffset()
    val shift = Modifier.locationSwipeShift(swipeOffset)
    WeatherStage(live) { openPreview ->
        LazyColumn(
            state = listState,
            modifier = Modifier
                .fillMaxSize()
                .locationSwipe(swipeOffset, state.savedLocations, state.selectedLocation, onSelectLocation)
                .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal)),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 28.dp + navigationBottom),
            verticalArrangement = Arrangement.spacedBy(12.dp),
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
                    Box(shift.fillMaxWidth().height(300.dp), contentAlignment = Alignment.Center) {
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

                item { Box(shift) { HeroSection(snapshot, nowMillis, openPreview) } }
                val rain = snapshot.rainDisplay(nowMillis)
                if (rain.showPanel) item { Box(shift) { RainPanel(snapshot, nowMillis, rain) } }
                item { Box(shift) { HourlySection(snapshot) } }
                item { Box(shift) { TodayTomorrowSection(snapshot) { selectedDay = it } } }
                // Rain radar sits between today/tomorrow and the 2-week outlook, and only
                // earns its space when rain is falling or due within 3 hours.
                if (rain.showRadar) item { Box(shift) { RadarSection(snapshot) } }
                item { Box(shift) { TwoWeekSection(snapshot) { selectedDay = it } } }
                item { Box(shift) { MetricsSection(snapshot) } }
                item { Box(shift) { SourcesSection(snapshot) } }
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
                        Text(weatherLabel(day.weatherCode), fontSize = 22.sp, fontWeight = FontWeight.Bold)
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
private fun RedesignHeader(
    state: WeatherUiState,
    onRefresh: () -> Unit,
    onUseDeviceLocation: () -> Unit,
    onSelectLocation: (WeatherLocation) -> Unit,
    onLocations: () -> Unit,
    onSettings: () -> Unit,
) {
    val location = state.selectedLocation
    val name = rememberDisplayPlaceName(location)
    val actions: @Composable () -> Unit = {
        Row {
            HeaderButton(onUseDeviceLocation) { Icon(Icons.Outlined.MyLocation, "現在地に切り替え", Modifier.size(20.dp)) }
            HeaderButton(onRefresh, enabled = !state.isRefreshing) {
                if (state.isRefreshing) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp, color = RedesignBlue)
                else Icon(Icons.Outlined.Refresh, "更新", Modifier.size(20.dp))
            }
            HeaderButton(onSettings) { Icon(Icons.Outlined.Settings, "設定", Modifier.size(20.dp)) }
            HeaderButton(onLocations) { Icon(Icons.Outlined.Add, "地点を追加・管理", Modifier.size(20.dp)) }
        }
    }
    Column {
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
                            if (location.isDeviceLocation()) {
                                Spacer(Modifier.width(6.dp))
                                Icon(Icons.Outlined.MyLocation, "現在地", Modifier.size(14.dp), tint = RedesignBlue)
                            }
                        }
                        Text(
                            if (state.isRefreshing) "更新中…" else "更新 ${freshnessText(state.snapshot?.updatedAtMillis)}",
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
                            place.shortName(), color = Color.White,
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
            containerColor = Color.Transparent,
            contentColor = Color.White,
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
private val panelTint = Brush.verticalGradient(listOf(Color(0xA3102135), Color(0xC2081526)))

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
// 1. Current conditions + rain
// ---------------------------------------------------------------------------

@Composable
private fun HeroSection(snapshot: WeatherSnapshot, nowMillis: Long, openPreview: () -> Unit) {
    val today = snapshot.forecastDays().firstOrNull()
    val temperature = snapshot.current.temperatureC?.roundToInt()?.toString() ?: "--"
    val shadow = TextStyle(shadow = Shadow(Color(0xCC000B19), Offset(0f, 3f), 12f))
    Column(
        Modifier.fillMaxWidth().padding(top = 10.dp, bottom = 18.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        BoxWithConstraints(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
            // Reserve equal shoulders so the degree sign never shifts the reading.
            val density = LocalDensity.current
            val limit = with(density) { (maxWidth / (temperature.length * .61f + .8f)).toSp() }
            val size = minOf(96f, limit.value).sp
            val shoulder = with(density) { (size * .4f).toDp() }
            Row(Modifier.semantics(mergeDescendants = true) {}) {
                Spacer(Modifier.width(shoulder))
                Text(temperature, color = Color.White, fontWeight = FontWeight.Thin,
                    fontSize = size, lineHeight = size * 1.06f, style = shadow, maxLines = 1)
                Text("°", Modifier.width(shoulder).padding(top = shoulder * .25f), color = Color.White,
                    fontWeight = FontWeight.Light, fontSize = size * .43f, style = shadow)
            }
        }
        Row(
            Modifier.clickable(role = Role.Button, onClickLabel = "天気プレビューを開く", onClick = openPreview)
                .heightIn(min = 48.dp).padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Spacer(Modifier.width(20.dp))
            Text(snapshot.effectiveCurrentWeatherLabel(nowMillis), color = Color.White, fontSize = 20.sp,
                modifier = Modifier.weight(1f, fill = false), style = shadow, textAlign = TextAlign.Center)
            Icon(Icons.Outlined.ExpandMore, null, Modifier.size(20.dp), tint = RedesignText.copy(alpha = .78f))
        }
        val details = listOfNotNull(
            "体感 ${snapshot.current.apparentTemperatureC.tempText()}",
            today?.let { "最高 ${it.maxTemperatureC.tempText()}" },
            today?.let { "最低 ${it.minTemperatureC.tempText()}" },
        )
        FlowRow(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterHorizontally),
        ) {
            details.forEach { Text(it, color = RedesignText, fontSize = 15.sp, style = shadow) }
        }
        Text(temperatureSourceText(snapshot), Modifier.padding(top = 6.dp), color = Color(0xFFD8E6F2),
            fontSize = 11.sp, style = shadow, textAlign = TextAlign.Center)
    }
}

@Composable
private fun RainPanel(snapshot: WeatherSnapshot, nowMillis: Long, display: RainDisplay) {
    val radar = snapshot.freshRadarPrecipitation(nowMillis)
    val nowcast = snapshot.freshRadarNowcast(nowMillis)
    val nextRain = display.nextRain

    Column(
        Modifier.fillMaxWidth().glassPanel().padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        if (display.showNow) {
            val radarRaining = radar?.isRaining() == true
            RainRow(
                title = if (radarRaining) "いま ${radar!!.intensityLabel()}" else "いま 雨（予報）",
                detail = if (radarRaining) {
                    "気象庁レーダー ${radarClockText(radar!!.observedAtMillis, snapshot)}観測 ・ " +
                        "${formatNumber(radar.intensityLowerBoundMmPerHour)}mm/h以上"
                } else {
                    "実況レーダーなし・予報モデルの値"
                },
            )
        }

        if (display.showNowcastStrip) nowcast?.let { NowcastStrip(it, snapshot) }

        if (nextRain != null && !nextRain.isCurrent) {
            RainRow(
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
private fun RainRow(title: String, detail: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        ForecastIcon(61, Modifier.size(30.dp))
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(title, color = RedesignText, fontWeight = FontWeight.Bold, fontSize = 15.sp)
            Text(detail, color = RedesignMuted, fontSize = 11.sp)
        }
    }
}

/** Next 60 minutes from JMA's nowcast: one bar per 5-minute step, real values only. */
@Composable
private fun NowcastStrip(nowcast: RadarNowcast, snapshot: WeatherSnapshot) {
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    fun currentBars() = HomePresentation.nowcastBars(nowcast.steps, System.currentTimeMillis())
    var bars by remember(nowcast) { mutableStateOf(currentBars()) }
    LaunchedEffect(nowcast, lifecycle) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while (true) {
                bars = currentBars()
                val next = HomePresentation.nextNowcastTick(bars) ?: break
                delay((next - System.currentTimeMillis()).coerceIn(1L, 60_000L))
            }
        }
    }

    if (bars.isEmpty()) return
    val labelStyle = TextStyle(color = RedesignMuted, fontSize = 11.sp)
    val measurer = rememberTextMeasurer()
    val widest = bars.maxOf { measurer.measure(it.minutes.toString(), labelStyle).size.width }
    val gap = 3.dp
    val minCell = with(LocalDensity.current) { widest.toDp() } + 2.dp
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text("1時間（分後） · 気象庁ナウキャスト", color = RedesignMuted, fontSize = 11.sp)
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            // Keep whole labels visible at both scroll limits, even with large fonts.
            val visible = ((maxWidth + gap) / (minCell + gap)).toInt().coerceIn(1, bars.size)
            val cell = maxOf(minCell, (maxWidth + gap) / visible - gap)
            val chartWidth = (cell + gap) * bars.size - gap
            Column(
                Modifier.horizontalScroll(rememberScrollState()).width(chartWidth),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(gap)) {
                    bars.forEach { (step, minutes) ->
                        val intensity = step.intensityLowerBoundMmPerHour
                        val time = radarClockText(step.validAtMillis, snapshot)
                        Column(
                            Modifier.weight(1f).clearAndSetSemantics {
                                val value = intensity?.let { "毎時${formatNumber(it)}ミリ" } ?: "欠測"
                                contentDescription = "${minutes}分後、$time、$value"
                            },
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(3.dp),
                        ) {
                            Box(Modifier.fillMaxWidth().height(34.dp), contentAlignment = Alignment.BottomCenter) {
                                NowcastBar(intensity)
                            }
                            Text(minutes.toString(), style = labelStyle, maxLines = 1)
                        }
                    }
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(radarClockText(bars.first().step.validAtMillis, snapshot), color = RedesignMuted, fontSize = 10.sp)
                    if (bars.any { it.step.intensityLowerBoundMmPerHour == null }) {
                        Text("灰色の棒は欠測", color = RedesignMuted, fontSize = 10.sp)
                    }
                    Text(radarClockText(bars.last().step.validAtMillis, snapshot), color = RedesignMuted, fontSize = 10.sp)
                }
            }
        }
    }
}

@Composable
private fun NowcastBar(intensity: Double?) {
    val fraction = HomePresentation.nowcastBarFraction(intensity)
    val bar = Modifier.fillMaxWidth().clip(RoundedCornerShape(5.dp))
    Box(when {
        intensity == null -> bar.height(34.dp).background(RedesignGray.copy(alpha = .18f))
        fraction == 0f -> bar.height(2.dp).background(RedesignGray.copy(alpha = .55f))
        else -> bar.height((34.dp * fraction).coerceAtLeast(5.dp))
            .background(Brush.verticalGradient(listOf(Color(0xFFACF1FF), Color(0xFF459EFF))))
    })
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

internal fun hourlyCellPixels(available: Int, minimum: Int): Int {
    val columns = (available / minimum).coerceAtLeast(1)
    return available / columns
}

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
        SectionTitle("1時間ごとの予報", trailing = "気温・降水確率", clock = true)
        if (hours.isEmpty()) {
            Text("時間予報を取得できません", Modifier.padding(horizontal = 16.dp), color = RedesignMuted)
            return@SectionCard
        }
        val days = snapshot.forecastDays().associateBy { it.date }
        BoxWithConstraints(Modifier.fillMaxWidth().padding(horizontal = 10.dp)) {
            val density = LocalDensity.current
            // Size from the actual label font, including Android nonlinear font scaling.
            val minimum = with(density) { maxOf(48.dp.roundToPx(), (12.sp.toPx() * 4.35f).roundToInt()) }
            val cellPx = hourlyCellPixels(constraints.maxWidth, minimum)
            val cell = with(density) { cellPx.toDp() }
            val viewport = cell * (constraints.maxWidth / cellPx.coerceAtLeast(1))
            val graphHeight = with(density) { 56.dp + 20.sp.toDp() }
            Column(
                Modifier.width(viewport).align(Alignment.Center).horizontalScroll(rememberScrollState())
                    .drawBehind {
                        drawRoundRect(Color(0x19C4EAFF), size = Size(cellPx.toFloat(), size.height),
                            cornerRadius = CornerRadius(14.dp.toPx()))
                    }
                    .padding(vertical = 8.dp),
            ) {
                Row {
                    hours.forEachIndexed { index, hour ->
                        val local = if (index == 0) LocalDateTime.now(zone) else LocalDateTime.parse(hour.time)
                        val day = days[local.toLocalDate().toString()]
                        Column(
                            Modifier.width(cell),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Text(
                                if (index == 0) "今" else hourLabel(hour.time),
                                color = if (index == 0) Color.White else RedesignMuted,
                                fontSize = 12.sp,
                                fontWeight = if (index == 0) FontWeight.SemiBold else FontWeight.Normal,
                            )
                            ForecastIcon(hour.weatherCode, Modifier.size(26.dp),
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
                            HomePresentation.hourlyProbabilityLabel(hour.precipitationProbability),
                            Modifier.width(cell), color = RedesignBlue, fontSize = 12.sp,
                            fontWeight = FontWeight.Medium, textAlign = TextAlign.Center,
                        )
                    }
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
private fun TodayTomorrowSection(snapshot: WeatherSnapshot, onClick: (DailyWeather) -> Unit) {
    val days = snapshot.forecastDays().take(2)
    if (days.isEmpty()) return
    AdaptiveTiles { tile ->
        days.forEachIndexed { index, day ->
            val dayHours = snapshot.hourly.filter { it.time.startsWith(day.date) }
            Column(
                tile.glassPanel()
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
                    ForecastIcon(day.weatherCode, Modifier.size(34.dp))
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
                        ForecastIcon(day.weatherCode, Modifier.padding(end = 10.dp).size(26.dp))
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
            MetricIcon(symbol, Modifier.size(17.dp))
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
                    Row(
                        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(RedesignSoftBlue).clickable { onSelectLocation(location) }.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        location.flagEmoji()?.let { flag ->
                            Text(flag, fontSize = 18.sp)
                            Spacer(Modifier.width(10.dp))
                        }
                        Text(location.name, color = RedesignText)
                    }
                }
                item { HorizontalDivider() }
                item { TextButton(onClick = onUseDeviceLocation) { Text("現在地を使う") } }
                items(state.savedLocations) { location ->
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Row(Modifier.weight(1f).clickable { onSelectLocation(location) }, verticalAlignment = Alignment.CenterVertically) {
                            location.flagEmoji()?.let { flag ->
                                Text(flag, fontSize = 16.sp)
                                Spacer(Modifier.width(8.dp))
                            }
                            Text(location.name, maxLines = 1, overflow = TextOverflow.Ellipsis)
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
