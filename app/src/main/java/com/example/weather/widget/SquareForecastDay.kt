package com.example.weather.widget

import com.example.weather.data.model.HourlyWeather
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId

internal val eveningStart = LocalTime.of(18, 0)

internal data class SquareForecastDay(val date: LocalDate, val tomorrow: Boolean, val halves: List<HalfDay>) {
    val dateLabel: String
        get() = "${if (tomorrow) "明日" else "今日"} ${date.monthValue}/${date.dayOfMonth}"
}

/** Hourly rows and the 18:00/00:00 boundaries all use the forecast location's wall time. */
internal fun squareForecastDay(hours: List<HourlyWeather>, zone: ZoneId, now: Instant): SquareForecastDay {
    val local = now.atZone(zone)
    val tomorrow = local.toLocalTime() >= eveningStart
    val date = local.toLocalDate().plusDays(if (tomorrow) 1 else 0)
    return SquareForecastDay(date, tomorrow, summarizeDay(hours, date))
}

/** On a clock jump, the next scheduled render always comes strictly after now. */
internal fun nextSquareWidgetBoundary(now: Instant, zones: Iterable<ZoneId>): Instant? =
    zones.minOfOrNull { zone ->
        val local = now.atZone(zone)
        val date = local.toLocalDate()
        val evening = date.atTime(eveningStart).atZone(zone).toInstant()
        if (evening.isAfter(now)) evening else date.plusDays(1).atStartOfDay(zone).toInstant()
    }
