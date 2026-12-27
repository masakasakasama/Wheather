package com.example.weather.ui.home

import com.example.weather.data.model.HourlyWeather
import com.example.weather.data.model.isRainCode
import com.example.weather.data.model.isSnowCode
import com.example.weather.data.model.parseForecastTime
import java.time.LocalDate
import java.time.LocalDateTime

/** Only forecast codes, never a temperature or a radar echo, identify the precipitation type. */
internal fun rainSnowSummary(hours: List<HourlyWeather>, day: LocalDate, now: LocalDateTime): String? {
    val types = hours.mapNotNull { hour ->
        val time = parseForecastTime(hour.time) ?: return@mapNotNull null
        if (time.toLocalDate() != day || time.isBefore(now)) return@mapNotNull null
        val isSnow = when {
            isRainCode(hour.weatherCode) -> false
            isSnowCode(hour.weatherCode) -> true
            else -> return@mapNotNull null
        }
        time to isSnow
    }.sortedBy { it.first }
    val firstSnow = types.indexOfFirst { it.second }
    if (firstSnow < 0) return null
    val firstRain = types.indexOfFirst { !it.second }
    val lastRain = types.indexOfLast { !it.second }
    val lastSnow = types.indexOfLast { it.second }
    return when {
        firstRain < 0 -> "雪の時間あり"
        types[lastRain].first < types[firstSnow].first -> "雨のち雪"
        types[lastSnow].first < types[firstRain].first -> "雪のち雨"
        else -> "雨・雪"
    }
}

/** A nudge about a separate forecast, not a new prediction or a rewrite of a long bulletin. */
internal fun regionalSnowNotice(issuedWeather: String?, modelReportsSnow: Boolean): String? {
    if (modelReportsSnow || issuedWeather == null || '雪' !in issuedWeather) return null
    val text = issuedWeather.trim()
    return if (text.length <= 10) text else "広域予報に雪の記載"
}
