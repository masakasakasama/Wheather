package com.example.weather.widget

import com.example.weather.data.model.HourlyWeather
import java.time.LocalDate
import java.time.LocalDateTime
import kotlin.math.roundToInt

internal data class HalfDay(val title: String, val condition: String, val range: String, val rain: String)

private fun condition(code: Int?) = when (code ?: -1) {
    0, 1 -> "晴れ"
    2 -> "薄曇り"
    3 -> "曇り"
    45, 48 -> "霧"
    in 51..57, in 61..67, in 80..82 -> "雨"
    in 71..77, 85, 86 -> "雪"
    95, 96, 99 -> "雷雨"
    else -> null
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
