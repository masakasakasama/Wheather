package com.example.weather.widget

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.glance.GlanceModifier
import androidx.glance.LocalContext
import androidx.glance.LocalSize
import androidx.glance.action.actionStartActivity
import androidx.glance.action.clickable
import androidx.glance.appwidget.AndroidRemoteViews
import androidx.glance.background
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.padding
import com.example.weather.MainActivity
import com.example.weather.data.cache.WidgetWeatherState
import com.example.weather.data.model.forecastZoneId
import java.time.Instant

/** The 2×2 widget: today's (from the evening, tomorrow's) two halves drawn as one card. */
@Composable
internal fun WeatherSquareWidgetContent(weather: WidgetWeatherState, now: Instant) {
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
        .atZone(zone).format(WidgetTimeFormat)
    val card = dayCard(place, day.dateLabel, halves, updated, size.width.value, size.height.value)
    val description = "$place ${day.dateLabel} " + halves.joinToString("、") {
        "${it.title} ${it.condition} ${it.range} 最大降水確率 ${it.rain}"
    } + " 更新 $updated"
    AndroidRemoteViews(
        remoteViews = animatedDay(LocalContext.current, card, halves, description),
        modifier = modifier,
    )
}
