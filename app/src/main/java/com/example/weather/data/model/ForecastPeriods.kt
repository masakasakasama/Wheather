package com.example.weather.data.model

/*
 * Open-Meteo reports precipitation, precipitation probability and rain weather codes for the
 * PRECEDING period: the value stamped 14:00 describes 13:00-14:00. The app labels a sample
 * with the start of its period, so these fields are taken from the following sample.
 * Wind gusts are the maximum of the preceding hour, so they move the same way.
 * Instantaneous fields (temperature, humidity, wind speed and direction) stay where they are.
 */

internal fun List<HourlyWeather>.toPeriodStart(): List<HourlyWeather> = mapIndexed { index, hour ->
    val next = getOrNull(index + 1)
    hour.copy(
        precipitationMm = next?.precipitationMm,
        precipitationProbability = next?.precipitationProbability,
        weatherCode = periodStartCode(hour.weatherCode, next?.weatherCode),
        windGustsKmh = next?.windGustsKmh,
    )
}

/** The last 15-minute sample has no period data of its own, so it is dropped. */
@JvmName("minutelyToPeriodStart")
internal fun List<MinutelyWeather>.toPeriodStart(): List<MinutelyWeather> =
    zipWithNext { minute, next ->
        minute.copy(
            precipitationMm = next.precipitationMm,
            precipitationProbability = next.precipitationProbability,
            weatherCode = periodStartCode(minute.weatherCode, next.weatherCode),
        )
    }

/** A wet next sample rains during this period; otherwise keep this sample's sky condition. */
private fun periodStartCode(own: Int?, next: Int?): Int? = when {
    next.isWetConditionCode() -> next
    !own.isWetConditionCode() -> own
    else -> next
}
