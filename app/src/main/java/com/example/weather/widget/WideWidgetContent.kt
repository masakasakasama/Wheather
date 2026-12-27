package com.example.weather.widget

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.glance.GlanceModifier
import androidx.glance.LocalSize
import androidx.glance.action.actionStartActivity
import androidx.glance.action.clickable
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.width
import androidx.glance.text.Text
import androidx.glance.unit.ColorProvider
import com.example.weather.MainActivity
import com.example.weather.data.cache.WidgetWeatherState
import com.example.weather.data.model.HourlyWeather
import com.example.weather.data.model.WeatherSnapshot
import com.example.weather.data.model.effectiveCurrentWeatherCode
import com.example.weather.data.model.effectiveMaxProbability
import com.example.weather.data.model.effectivePrecipitationSum
import com.example.weather.data.model.forecastDays
import com.example.weather.data.model.fromHourOf
import com.example.weather.data.model.today
import com.example.weather.data.model.zoneOrTokyo
import java.time.LocalDateTime

/** The wide widget: what is shown depends on the size the host gives it. */
@Composable
internal fun WeatherWidgetContent(weather: WidgetWeatherState) {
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

@Composable
private fun SmallWidget(snapshot: WeatherSnapshot, place: String, modifier: GlanceModifier) {
    val today = snapshot.today()
    val todayHours = today?.let { snapshot.hourly.onDay(it.date) }.orEmpty()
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
        val probability = today.effectiveMaxProbability(todayHours).percentText()
        val amount = today.effectivePrecipitationSum(todayHours).mmText()
        Text("降水 $probability / $amount", style = widgetText(12, muted = true))
        Text(nextRainText(snapshot), style = widgetText(11, muted = true), maxLines = 1)
    }
}

@Composable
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
            val updated = formatHourMinute(snapshot.updatedAtMillis)
            Text("${temperatureSourceLabel(snapshot)} ・ 更新 $updated", style = widgetText(9, muted = true))
        }
        Row(GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text("${snapshot.current.temperatureC?.roundText() ?: "--"}°", style = widgetText(32, bold = true))
            Spacer(GlanceModifier.width(10.dp))
            val high = snapshot.today()?.maxTemperatureC?.roundText() ?: "--"
            val low = snapshot.today()?.minTemperatureC?.roundText() ?: "--"
            val airQuality = snapshot.airQuality?.europeanAqi?.toString() ?: "--"
            Text("H $high° / L $low° / AQI $airQuality", style = widgetText(12, muted = true))
        }
        Spacer(GlanceModifier.height(6.dp))
        Text(hours.joinToString(" ") { it.precipitationProbability.percentText() }, style = widgetText(12))
        Text(hours.joinToString(" ") { "${it.temperatureC?.roundText() ?: "--"}°" }, style = widgetText(12, muted = true))
    }
}

@Composable
private fun LargeWidget(snapshot: WeatherSnapshot, place: String, modifier: GlanceModifier) {
    val hours = snapshot.upcomingHours(48)
    val todayMax = hours.take(24).mapNotNull { it.precipitationProbability }.maxOrNull()
    val tomorrowMax = hours.drop(24).take(24).mapNotNull { it.precipitationProbability }.maxOrNull()
    Column(modifier) {
        MediumWidget(snapshot, place, GlanceModifier.fillMaxWidth())
        Spacer(GlanceModifier.height(8.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            snapshot.forecastDays().take(3).forEach { day ->
                val dayHours = snapshot.hourly.onDay(day.date)
                WidgetIcon(day.weatherCode, 22)
                val high = day.maxTemperatureC?.roundText() ?: "--"
                val low = day.minTemperatureC?.roundText() ?: "--"
                val amount = day.effectivePrecipitationSum(dayHours).mmText()
                Text("${day.date.takeLast(5)} $high/$low°\n$amount", style = widgetText(11), maxLines = 2)
                Spacer(GlanceModifier.width(4.dp))
            }
        }
        Text(
            "今後48h ${todayMax.percentText()} / ${tomorrowMax.percentText()}",
            style = widgetText(11, muted = true),
        )
    }
}

private fun List<HourlyWeather>.onDay(date: String): List<HourlyWeather> = filter { it.time.take(10) == date }

private fun WeatherSnapshot.upcomingHours(count: Int): List<HourlyWeather> =
    hourly.fromHourOf(LocalDateTime.now(zoneOrTokyo(timezone))).take(count)
