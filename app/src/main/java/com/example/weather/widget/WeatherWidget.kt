package com.example.weather.widget

import java.time.LocalDateTime
import com.example.weather.data.model.HourlyWeather
import com.example.weather.data.model.zoneOrTokyo
import com.example.weather.data.model.fromHourOf
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.LocalSize
import androidx.glance.action.actionStartActivity
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.provideContent
import androidx.glance.background
import androidx.glance.currentState
import androidx.glance.layout.Alignment
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.width
import androidx.glance.state.PreferencesGlanceStateDefinition
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import com.example.weather.AppServices
import com.example.weather.MainActivity
import com.example.weather.data.cache.WidgetMode
import com.example.weather.data.cache.WidgetWeatherState
import com.example.weather.data.model.CurrentTemperatureKind
import com.example.weather.data.model.WeatherSnapshot
import com.example.weather.data.model.effectiveCurrentWeatherCode
import com.example.weather.data.model.effectiveMaxProbability
import com.example.weather.data.model.effectivePrecipitationSum
import com.example.weather.data.model.forecastDays
import com.example.weather.data.model.forecastZoneId
import com.example.weather.data.model.hasFreshObservation
import com.example.weather.data.model.isDeviceLocation
import com.example.weather.data.model.today
import com.example.weather.data.model.weatherLabel
import com.example.weather.ui.formatHourMinute
import com.example.weather.ui.nextRainText
import com.example.weather.ui.place.displayCity
import com.example.weather.ui.sky.ForecastArt
import com.example.weather.ui.sky.artIndex
import com.example.weather.worker.WeatherRefreshWorker
import kotlinx.coroutines.flow.first
import java.time.Instant
import java.time.format.DateTimeFormatter

internal fun installedWeatherWidgets(context: Context): Map<Int, String> = buildMap {
    val manager = AppWidgetManager.getInstance(context)
    for ((receiver, label) in listOf(
        WeatherWidgetReceiver::class.java to "横長",
        WeatherSquareWidgetReceiver::class.java to "2×2",
    )) {
        for (id in manager.getAppWidgetIds(ComponentName(context, receiver))) put(id, label)
    }
}

abstract class LocationWidget : GlanceAppWidget() {
    override suspend fun onDelete(context: Context, glanceId: GlanceId) {
        val widgetId = GlanceAppWidgetManager(context).getAppWidgetId(glanceId)
        AppServices.cache.widgets.configure(mapOf(widgetId to WidgetMode.CURRENT), null)
    }
}

class WeatherWidget : LocationWidget() {
    override val sizeMode = SizeMode.Responsive(
        setOf(
            DpSize(110.dp, 72.dp),
            DpSize(220.dp, 110.dp),
            DpSize(320.dp, 180.dp),
        ),
    )

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        AppServices.init(context)
        val updates = AppServices.cache.widgets.state(GlanceAppWidgetManager(context).getAppWidgetId(id))
        val first = updates.first()
        provideContent {
            // updateAll may reuse a live Glance composition. Follow commits instead of
            // capturing the first snapshot for the whole session.
            val weather by updates.collectAsState(initial = first)
            WeatherWidgetContent(weather)
        }
    }
}

abstract class CachedWidgetReceiver : GlanceAppWidgetReceiver() {
    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        super.onUpdate(context, appWidgetManager, appWidgetIds)
        // Host add/update only. Repository updateAll must not recursively request the network.
        WeatherRefreshWorker.onWidgetUpdate(context)
    }
}

internal fun WidgetWeatherState.placeLabel(): String {
    if (mode == WidgetMode.BASE) {
        val name = selectedLocation?.displayCity() ?: return "拠点未設定"
        return if (previous) "拠点・前回：$name" else "拠点・$name"
    }
    val place = snapshot?.location ?: return selectedLocation?.displayCity() ?: "現在地"
    if (place.isDeviceLocation()) {
        if (previous) return devicePlaceName?.let { "前回：$it" } ?: "前回・地名未取得"
        return devicePlaceName ?: "現在地"
    }
    return if (previous) "前回：${place.displayCity()}" else place.displayCity()
}

class WeatherWidgetReceiver : CachedWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = WeatherWidget()
}

class WeatherSquareWidget : LocationWidget() {
    override val sizeMode = SizeMode.Exact
    override val stateDefinition = PreferencesGlanceStateDefinition

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        AppServices.init(context)
        val updates = AppServices.cache.widgets.state(GlanceAppWidgetManager(context).getAppWidgetId(id))
        val first = updates.first()
        provideContent {
            // updateAll may reuse a live Glance composition. Follow commits instead of
            // capturing the first snapshot for the whole session.
            val weather by updates.collectAsState(initial = first)
            // A clock rollover changes the render even when the forecast cache has not changed.
            val clockRevision = currentState(SquareWidgetClock.revision)
            val now = remember(weather, clockRevision) { Instant.now() }
            WeatherSquareWidgetContent(weather, now)
        }
    }
}

class WeatherSquareWidgetReceiver : CachedWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = WeatherSquareWidget()

    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        super.onUpdate(context, appWidgetManager, appWidgetIds)
        SquareWidgetClockWorker.enqueue(context, redraw = false)
    }

    override fun onDisabled(context: Context) {
        super.onDisabled(context)
        SquareWidgetClockWorker.enqueue(context, redraw = false)
    }
}

@androidx.compose.runtime.Composable
private fun WeatherWidgetContent(weather: WidgetWeatherState) {
    val snapshot = weather.snapshot
    val place = weather.placeLabel()
    val size = LocalSize.current
    val modifier = GlanceModifier
        .fillMaxSize()
        .background(ColorProvider(Color(0xFF050505)))
        .clickable(actionStartActivity<MainActivity>())
        .padding(12.dp)

    when {
        snapshot == null -> EmptyWidget(weather, modifier)
        size.width < 180.dp -> SmallWidget(snapshot, place, modifier)
        size.height < 160.dp -> MediumWidget(snapshot, place, modifier)
        else -> LargeWidget(snapshot, place, modifier)
    }
}

@androidx.compose.runtime.Composable
private fun EmptyWidget(weather: WidgetWeatherState, modifier: GlanceModifier) {
    val message = when {
        weather.mode == WidgetMode.BASE && weather.selectedLocation == null -> "アプリの＋ → ウィジェット設定"
        weather.failed && weather.mode == WidgetMode.CURRENT -> "アプリで現在地を確認"
        weather.failed -> "取得失敗・次回更新待ち"
        else -> "天気を取得中"
    }
    Column(modifier, verticalAlignment = Alignment.CenterVertically) {
        Text("📍 ${weather.placeLabel().substringBefore(" (")}", style = widgetText(15, bold = true), maxLines = 1)
        Spacer(GlanceModifier.height(6.dp))
        Text(message, style = widgetText(11, muted = true))
    }
}

@androidx.compose.runtime.Composable
private fun WeatherSquareWidgetContent(weather: WidgetWeatherState, now: Instant) {
    val snapshot = weather.snapshot
    val place = weather.placeLabel()
    val size = LocalSize.current
    val modifier = GlanceModifier.fillMaxSize().clickable(actionStartActivity<MainActivity>())
    if (snapshot == null) {
        EmptyWidget(weather, modifier.background(Color(0xFF102135)).padding(10.dp))
        return
    }
    val zone = snapshot.forecastZoneId()
    val day = squareForecastDay(snapshot.hourly, zone, now)
    val halves = day.halves
    val updated = Instant.ofEpochMilli(snapshot.updatedAtMillis)
        .atZone(zone).format(DateTimeFormatter.ofPattern("HH:mm"))
    val card = dayCard(place, day.dateLabel, halves, updated, size.width.value, size.height.value)
    val description = "$place ${day.dateLabel} " + halves.joinToString("、") {
        "${it.title} ${it.condition} ${it.range} 最大降水確率 ${it.rain}"
    } + " 更新 $updated"
    androidx.glance.appwidget.AndroidRemoteViews(
        remoteViews = animatedDay(androidx.glance.LocalContext.current, card, halves, description),
        modifier = modifier,
    )
}

@androidx.compose.runtime.Composable
private fun SmallWidget(snapshot: WeatherSnapshot, place: String, modifier: GlanceModifier) {
    val today = snapshot.today()
    val todayHours = today?.let { day ->
        snapshot.hourly.filter { it.time.take(10) == day.date }
    }.orEmpty()
    val currentWeatherCode = snapshot.effectiveCurrentWeatherCode()
    Column(modifier) {
        Text(
            "📍 $place ・ ${temperatureSourceLabel(snapshot)}",
            style = widgetText(9, muted = true),
            maxLines = 1,
        )
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("${snapshot.current.temperatureC?.roundText() ?: "--"}°", style = widgetText(28, bold = true))
            Spacer(GlanceModifier.width(8.dp))
            WidgetIcon(currentWeatherCode, 26)
        }
        Text("降水 ${today.effectiveMaxProbability(todayHours).percentText()} / ${today.effectivePrecipitationSum(todayHours).mmText()}", style = widgetText(12, muted = true))
        Text(nextRainText(snapshot), style = widgetText(11, muted = true), maxLines = 1)
    }
}

@androidx.compose.runtime.Composable
private fun MediumWidget(snapshot: WeatherSnapshot, place: String, modifier: GlanceModifier) {
    val hours = snapshot.upcomingHours(6)
    Column(modifier) {
        Row(GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(
                "📍 $place",
                style = widgetText(11, bold = true),
                maxLines = 1,
            )
            Spacer(GlanceModifier.width(8.dp))
            Text("${temperatureSourceLabel(snapshot)} ・ 更新 ${formatHourMinute(snapshot.updatedAtMillis)}", style = widgetText(9, muted = true))
        }
        Row(GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text("${snapshot.current.temperatureC?.roundText() ?: "--"}°", style = widgetText(32, bold = true))
            Spacer(GlanceModifier.width(10.dp))
            Text("H ${snapshot.today()?.maxTemperatureC?.roundText() ?: "--"}° / L ${snapshot.today()?.minTemperatureC?.roundText() ?: "--"}° / AQI ${snapshot.airQuality?.europeanAqi?.toString() ?: "--"}", style = widgetText(12, muted = true))
        }
        Spacer(GlanceModifier.height(6.dp))
        Text(hours.joinToString(" ") { it.precipitationProbability.percentText() }, style = widgetText(12))
        Text(hours.joinToString(" ") { "${it.temperatureC?.roundText() ?: "--"}°" }, style = widgetText(12, muted = true))
    }
}

@androidx.compose.runtime.Composable
private fun LargeWidget(snapshot: WeatherSnapshot, place: String, modifier: GlanceModifier) {
    val hours = snapshot.upcomingHours(48)
    val todayMax = hours.take(24).mapNotNull { it.precipitationProbability }.maxOrNull()
    val tomorrowMax = hours.drop(24).take(24).mapNotNull { it.precipitationProbability }.maxOrNull()
    Column(modifier) {
        MediumWidget(snapshot, place, GlanceModifier.fillMaxWidth())
        Spacer(GlanceModifier.height(8.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            snapshot.forecastDays().take(3).forEach { day ->
                val dayHours = snapshot.hourly.filter { it.time.take(10) == day.date }
                WidgetIcon(day.weatherCode, 22)
                Text("${day.date.takeLast(5)} ${day.maxTemperatureC?.roundText() ?: "--"}/${day.minTemperatureC?.roundText() ?: "--"}°\n${day.effectivePrecipitationSum(dayHours).mmText()}",
                    style = widgetText(11), maxLines = 2)
                Spacer(GlanceModifier.width(4.dp))
            }
        }
        Text(
            "今後48h ${todayMax.percentText()} / ${tomorrowMax.percentText()}",
            style = widgetText(11, muted = true),
        )
    }
}

private fun widgetText(
    size: Int,
    bold: Boolean = false,
    muted: Boolean = false,
    color: Color? = null,
): TextStyle {
    return TextStyle(
        color = ColorProvider(color ?: if (muted) Color(0xFFB8B8B8) else Color(0xFFF4F4F4)),
        fontSize = size.sp,
        fontWeight = if (bold) FontWeight.Bold else FontWeight.Normal,
    )
}

private fun temperatureSourceLabel(snapshot: WeatherSnapshot): String {
    val source = snapshot.currentTemperatureSource
    return if (source.hasFreshObservation()) {
        source.dataTimeMillis?.let { "実況 ${formatHourMinute(it)}" } ?: "実況"
    } else if (source.kind == CurrentTemperatureKind.OBSERVATION) {
        "前回実況"
    } else {
        "推定 ${source.modelCount.coerceAtLeast(1)}モデル"
    }
}

private fun Double.roundText(): String = "%.0f".format(this)
private fun Double.oneDecimal(): String = "%.1f".format(this)
private fun Double?.mmText(): String = this?.let { "${it.oneDecimal()}mm" } ?: "--mm"
private fun Int?.percentText(): String = this?.let { "$it%" } ?: "--%"

@androidx.compose.runtime.Composable
private fun WidgetIcon(code: Int?, size: Int) {
    val index = artIndex(code)
    if (index == null) Text("–", style = widgetText(14))
    else androidx.glance.Image(
        provider = androidx.glance.ImageProvider(ForecastArt.get(androidx.glance.LocalContext.current, index)),
        contentDescription = weatherLabel(code),
        modifier = GlanceModifier.width(size.dp).height(size.dp),
    )
}

private fun WeatherSnapshot.upcomingHours(count: Int): List<HourlyWeather> =
    hourly.fromHourOf(LocalDateTime.now(zoneOrTokyo(timezone))).take(count)
