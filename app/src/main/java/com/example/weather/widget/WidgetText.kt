package com.example.weather.widget

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceModifier
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.LocalContext
import androidx.glance.layout.Alignment
import androidx.glance.layout.Column
import androidx.glance.layout.Spacer
import androidx.glance.layout.height
import androidx.glance.layout.width
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import com.example.weather.data.cache.WidgetMode
import com.example.weather.data.cache.WidgetWeatherState
import com.example.weather.data.model.CurrentTemperatureKind
import com.example.weather.data.model.TokyoZone
import com.example.weather.data.model.WeatherSnapshot
import com.example.weather.data.model.hasFreshObservation
import com.example.weather.data.model.isDeviceLocation
import com.example.weather.data.model.weatherLabel
import com.example.weather.ui.place.displayCity
import com.example.weather.ui.sky.ForecastArt
import com.example.weather.ui.sky.artIndex
import java.time.Instant
import java.time.format.DateTimeFormatter

/** 24-hour "09:05", as every time on the widgets is written. */
internal val WidgetTimeFormat: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm")

internal fun formatHourMinute(epochMillis: Long): String = Instant.ofEpochMilli(epochMillis)
    .atZone(TokyoZone)
    .format(WidgetTimeFormat)

internal fun Double.roundText(): String = "%.0f".format(this)
internal fun Double.oneDecimal(): String = "%.1f".format(this)
internal fun Double?.mmText(): String = this?.let { "${it.oneDecimal()}mm" } ?: "--mm"
internal fun Int?.percentText(): String = this?.let { "$it%" } ?: "--%"

internal fun widgetText(
    size: Int,
    bold: Boolean = false,
    muted: Boolean = false,
): TextStyle = TextStyle(
    color = ColorProvider(if (muted) Color(0xFFB8B8B8) else Color(0xFFF4F4F4)),
    fontSize = size.sp,
    fontWeight = if (bold) FontWeight.Bold else FontWeight.Normal,
)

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

internal fun temperatureSourceLabel(snapshot: WeatherSnapshot): String {
    val source = snapshot.currentTemperatureSource
    return if (source.hasFreshObservation()) {
        source.dataTimeMillis?.let { "実況 ${formatHourMinute(it)}" } ?: "実況"
    } else if (source.kind == CurrentTemperatureKind.OBSERVATION) {
        "前回実況"
    } else {
        "推定 ${source.modelCount.coerceAtLeast(1)}モデル"
    }
}

@Composable
internal fun WidgetIcon(code: Int?, size: Int) {
    val index = artIndex(code)
    if (index == null) {
        Text("–", style = widgetText(14))
    } else {
        Image(
            provider = ImageProvider(ForecastArt.get(LocalContext.current, index)),
            contentDescription = weatherLabel(code),
            modifier = GlanceModifier.width(size.dp).height(size.dp),
        )
    }
}

@Composable
internal fun EmptyWidget(weather: WidgetWeatherState, modifier: GlanceModifier) {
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
