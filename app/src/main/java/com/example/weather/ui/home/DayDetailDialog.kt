package com.example.weather.ui.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.weather.data.model.DailyWeather
import com.example.weather.data.model.WeatherSnapshot
import com.example.weather.data.model.weatherLabel
import com.example.weather.ui.sky.ForecastIcon
import java.time.LocalDate
import java.time.LocalDateTime

@Composable
internal fun DayDetailDialog(
    day: DailyWeather,
    snapshot: WeatherSnapshot?,
    forecastTime: LocalDateTime?,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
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
                val high = HomePresentation.temperatureLabel(day.maxTemperatureC)
                val low = HomePresentation.temperatureLabel(day.minTemperatureC)
                Text("最高 $high / 最低 $low")
                val probability = day.maxPrecipitationProbability?.let { "$it%" } ?: "--"
                Text("降水確率 $probability / 雨量 ${day.precipitationSumMm.mmText()}")
                Text("風 ${dayWindLabel(day.windSpeedMaxKmh, day.windGustsMaxKmh)}")
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("閉じる") } },
    )
}
