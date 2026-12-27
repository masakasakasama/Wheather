package com.example.weather.data.model

import java.time.LocalDateTime

/** The hours from the one [now] falls in onwards, in list order; unreadable timestamps are dropped. */
internal fun List<HourlyWeather>.fromHourOf(now: LocalDateTime): List<HourlyWeather> {
    val start = now.startOfHour()
    return filter { hour -> parseForecastTime(hour.time)?.let { !it.isBefore(start) } == true }
}
