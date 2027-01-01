package com.example.weather.ui.home

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.weather.data.model.DailyWeather
import com.example.weather.data.model.WeatherSnapshot
import com.example.weather.data.model.effectivePrecipitationSum
import com.example.weather.data.model.weatherLabel
import com.example.weather.data.model.weatherScene
import com.example.weather.ui.sky.ForecastIcon
import com.example.weather.ui.sky.isSnow
import java.time.LocalDate
import java.time.LocalDateTime

@Composable
internal fun TodayTomorrowSection(snapshot: WeatherSnapshot, now: LocalDateTime, onClick: (DailyWeather) -> Unit) {
    val today = now.toLocalDate()
    val dates = listOf(today, today.plusDays(1))
    val daily = snapshot.daily.associateBy { it.date }
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val gap = Arrangement.spacedBy(8.dp)
        val cards: @Composable (Modifier) -> Unit = { modifier ->
            dates.forEachIndexed { index, date ->
                val title = if (index == 0) "今日" else "明日"
                ForecastDayTile(title, date, daily[date.toString()], snapshot, now, modifier, onClick)
            }
        }
        // 320–412dp phones keep two columns at normal and moderately enlarged fonts.
        // Stack only when the user's type scale makes two readable cards impossible.
        if (maxWidth < scaledWidth(220)) {
            Column(verticalArrangement = gap) { cards(Modifier.fillMaxWidth()) }
        } else {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = gap) { cards(Modifier.weight(1f)) }
        }
    }
}

internal fun dayWeatherLabel(day: DailyWeather, snapshot: WeatherSnapshot, date: LocalDate, now: LocalDateTime): String {
    val normal = weatherLabel(day.weatherCode)
    val snow = rainSnowSummary(snapshot.hourly, date, now) ?: return normal
    return if (snow == "雪の時間あり" && weatherScene(day.weatherCode).isSnow) normal else snow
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
    val click = if (day != null) {
        Modifier.clickable(role = Role.Button, onClickLabel = "予報の詳細") { onClick(day) }
    } else {
        Modifier
    }
    Column(
        modifier.glassPanel().then(click).padding(horizontal = 11.dp, vertical = 9.dp),
        verticalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(7.dp),
            verticalArrangement = Arrangement.spacedBy(1.dp),
        ) {
            Text(title, color = HomeColors.Text, fontWeight = FontWeight.Bold, fontSize = 17.sp)
            Text("${HomePresentation.shortDate(date.toString())}（${HomePresentation.weekdayLabel(date.toString())}）",
                color = HomeColors.Muted, fontSize = 11.sp, modifier = Modifier.padding(top = 4.dp))
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
            ForecastIcon(previewCode, Modifier.size(34.dp))
            Text(label, color = HomeColors.Text, fontSize = 14.sp, fontWeight = FontWeight.SemiBold,
                modifier = Modifier.weight(1f))
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            DayTemperature("最高", day?.maxTemperatureC, HomeColors.Warm)
            DayTemperature("最低", day?.minTemperatureC, HomeColors.Low)
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(5.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            val probability = day?.maxPrecipitationProbability?.let { "$it%" } ?: "--"
            Text("降水 $probability", color = HomeColors.Accent, fontSize = 11.sp)
            day?.effectivePrecipitationSum(dayHours)?.let { Text(it.mmText(), color = HomeColors.Muted, fontSize = 11.sp) }
        }
        Text(
            "風 ${dayWindLabel(day?.windSpeedMaxKmh, day?.windGustsMaxKmh)}",
            color = if (isStrongWind(day?.windSpeedMaxKmh)) HomeColors.Warm else HomeColors.Muted,
            fontSize = 11.sp,
        )
    }
}

@Composable
private fun DayTemperature(label: String, value: Double?, color: Color) {
    Row(horizontalArrangement = Arrangement.spacedBy(3.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(label, color = HomeColors.Muted, fontSize = 9.sp)
        Text(HomePresentation.temperatureLabel(value), color = color, fontWeight = FontWeight.Bold, fontSize = 18.sp)
    }
}
