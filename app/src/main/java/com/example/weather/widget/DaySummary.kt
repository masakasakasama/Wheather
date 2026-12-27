package com.example.weather.widget

import com.example.weather.data.model.HourlyWeather
import com.example.weather.data.model.WeatherScene
import com.example.weather.data.model.weatherScene
import java.time.LocalDate
import java.time.LocalDateTime
import kotlin.math.roundToInt

internal data class HalfDay(val title: String, val condition: String, val range: String, val rain: String)

// Differs from weatherLabel on purpose: the half-day line calls 0 and 1 晴れ, and 2 薄曇り.
private fun condition(code: Int?) = when (weatherScene(code)) {
    WeatherScene.CLEAR -> "晴れ"
    WeatherScene.PARTLY -> if (code == 2) "薄曇り" else "晴れ"
    WeatherScene.CLOUDY -> "曇り"
    WeatherScene.FOG -> "霧"
    WeatherScene.DRIZZLE, WeatherScene.RAIN, WeatherScene.SHOWER -> "雨"
    WeatherScene.SNOW, WeatherScene.SNOW_SHOWER -> "雪"
    WeatherScene.STORM -> "雷雨"
    WeatherScene.UNKNOWN -> null
}

// Hourly timestamps are local wall time at the forecast location.
internal fun summarizeDay(hours: List<HourlyWeather>, date: LocalDate): List<HalfDay> {
    val byHalf = hours.mapNotNull { row ->
        val at = runCatching { LocalDateTime.parse(row.time) }.getOrNull() ?: return@mapNotNull null
        if (at.toLocalDate() == date) (at.hour / 12) to row else null
    }.groupBy({ it.first }, { it.second })
    return listOf("午前", "午後").mapIndexed { index, title ->
        val period = byHalf[index].orEmpty()
        val counts = period.mapNotNull { condition(it.weatherCode) }.groupingBy { it }.eachCount()
        val label = listOf("雷雨", "雪", "雨").firstOrNull { it in counts }
            ?: counts.maxByOrNull { it.value }?.key ?: "予報なし"
        val temps = period.mapNotNull { it.temperatureC }.filter { it.isFinite() }.map { it.roundToInt() }
        val low = temps.minOrNull()
        val high = temps.maxOrNull()
        val range = when {
            low == null -> "–"
            low == high -> "$low°"
            else -> "$low–$high°"
        }
        val chance = period.mapNotNull { it.precipitationProbability }.filter { it in 0..100 }.maxOrNull()
        HalfDay(title, label, range, chance?.let { "$it%" } ?: "–")
    }
}
