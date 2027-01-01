package com.example.weather.ui.home

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.weather.data.model.DailyWeather
import com.example.weather.data.model.WeatherSnapshot
import com.example.weather.data.model.forecastDays
import com.example.weather.ui.sky.ForecastIcon

@Composable
internal fun TwoWeekSection(snapshot: WeatherSnapshot, onClick: (DailyWeather) -> Unit) {
    val days = snapshot.forecastDays().drop(2).take(12)
    if (days.isEmpty()) return
    val periodMin = days.mapNotNull { it.minTemperatureC }.minOrNull()
    val periodMax = days.mapNotNull { it.maxTemperatureC }.maxOrNull()
    SectionCard {
        SectionTitle("この先2週間", trailing = "8日目以降は参考")
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            val stacked = maxWidth < scaledWidth(290)
            Column {
                days.forEachIndexed { index, day ->
                    OutlookRow(day, lowConfidence = index >= 6, stacked, periodMin, periodMax, onClick)
                    if (index != days.lastIndex) {
                        HorizontalDivider(Modifier.padding(horizontal = 16.dp), color = HomeColors.Divider)
                    }
                }
            }
        }
    }
}

/** One day; in two lines when [stacked]. A [lowConfidence] day is dimmed and has no details. */
@Composable
private fun OutlookRow(
    day: DailyWeather,
    lowConfidence: Boolean,
    stacked: Boolean,
    periodMin: Double?,
    periodMax: Double?,
    onClick: (DailyWeather) -> Unit,
) {
    val rowModifier = if (lowConfidence) Modifier.fillMaxWidth() else Modifier.fillMaxWidth().clickable { onClick(day) }
    val row = rowModifier.alpha(if (lowConfidence) 0.6f else 1f)
        .padding(horizontal = 16.dp, vertical = 10.dp)
    if (stacked) {
        Column(row) {
            Row(verticalAlignment = Alignment.CenterVertically) { OutlookSummary(day, lowConfidence) }
            Row(verticalAlignment = Alignment.CenterVertically) { OutlookTemperatures(day, periodMin, periodMax) }
        }
    } else {
        Row(row, verticalAlignment = Alignment.CenterVertically) {
            OutlookSummary(day, lowConfidence)
            OutlookTemperatures(day, periodMin, periodMax)
        }
    }
}

/** Date, icon, chance of rain and the day's strongest wind. */
@Composable
private fun OutlookSummary(day: DailyWeather, lowConfidence: Boolean) {
    val weekendColor = when (HomePresentation.weekendKind(day.date)) {
        1 -> HomeColors.Low
        2 -> HomeColors.Red
        else -> HomeColors.Text
    }
    Column(Modifier.width(scaledWidth(44))) {
        Text(HomePresentation.weekdayLabel(day.date), color = weekendColor, fontWeight = FontWeight.Bold, fontSize = 14.sp)
        Text(HomePresentation.shortDate(day.date), color = HomeColors.Muted, fontSize = 10.sp)
    }
    ForecastIcon(day.weatherCode, Modifier.padding(end = 10.dp).size(32.dp))
    Column(Modifier.width(scaledWidth(40))) {
        Text(
            if (lowConfidence) "参考" else day.maxPrecipitationProbability?.let { "$it%" } ?: "--",
            color = if (lowConfidence) HomeColors.Muted else HomeColors.Accent,
            fontSize = 12.sp,
        )
        Text(
            windLabel(day.windSpeedMaxKmh),
            color = if (isStrongWind(day.windSpeedMaxKmh)) HomeColors.Warm else HomeColors.Muted,
            fontSize = 10.sp,
            maxLines = 1,
        )
    }
}

/** Low, the range within the whole period, high. */
@Composable
private fun RowScope.OutlookTemperatures(day: DailyWeather, periodMin: Double?, periodMax: Double?) {
    Text(
        HomePresentation.temperatureLabel(day.minTemperatureC),
        Modifier.width(scaledWidth(38)),
        color = HomeColors.Low,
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
        HomePresentation.temperatureLabel(day.maxTemperatureC),
        Modifier.width(scaledWidth(38)),
        color = HomeColors.Warm,
        fontWeight = FontWeight.Bold,
        fontSize = 14.sp,
    )
}

@Composable
private fun TemperatureRangeBar(low: Double?, high: Double?, periodMin: Double?, periodMax: Double?, modifier: Modifier) {
    Canvas(modifier) {
        val radius = CornerRadius(size.height / 2f, size.height / 2f)
        drawRoundRect(HomeColors.Track, cornerRadius = radius)
        if (low == null || high == null || periodMin == null || periodMax == null) return@Canvas
        val start = HomePresentation.rangeFraction(low, periodMin, periodMax) * size.width
        val end = HomePresentation.rangeFraction(high, periodMin, periodMax) * size.width
        val width = (end - start).coerceAtLeast(size.height)
        drawRoundRect(
            brush = Brush.horizontalGradient(listOf(HomeColors.Low, HomeColors.Warm), startX = start, endX = start + width),
            topLeft = Offset(start.coerceAtMost(size.width - width), 0f),
            size = Size(width, size.height),
            cornerRadius = radius,
        )
    }
}
