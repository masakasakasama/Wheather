package com.example.weather.data.model

import java.time.Instant

/** Past the 10-minute foreground refresh, a forecast is no longer presented as current. */
internal const val STALE_AFTER_MILLIS = 15 * 60_000L
private const val AgedAfterMillis = 60 * 60_000L

internal fun WeatherSnapshot.isStale(nowMillis: Long): Boolean = nowMillis - updatedAtMillis >= STALE_AFTER_MILLIS

/** So old that its "current" values are replaced by the forecast for the hour in progress. */
internal fun WeatherSnapshot.isAged(nowMillis: Long): Boolean = nowMillis - updatedAtMillis >= AgedAfterMillis

/**
 * The snapshot as it should be drawn at [nowMillis]. An observation from hours ago must not
 * appear as "now", so an aged one takes its current values from this hour's forecast.
 */
internal fun WeatherSnapshot.agedTo(nowMillis: Long): WeatherSnapshot {
    if (!isAged(nowMillis)) return this
    val now = Instant.ofEpochMilli(nowMillis).atZone(forecastZoneId()).toLocalDateTime()
    val projected = applyConsumerForecastProjection(now)
    val hour = projected.hourly.firstOrNull { parseForecastTime(it.time) == now.startOfHour() }
    return projected.copy(
        current = CurrentWeather(
            temperatureC = hour?.temperatureC,
            humidityPercent = hour?.humidityPercent,
            weatherCode = hour?.weatherCode,
            // The hourly sum: without an amount, a rain code would read as dry.
            precipitationMm = hour?.precipitationMm,
            windSpeedKmh = hour?.windSpeedKmh,
            windDirectionDeg = hour?.windDirectionDeg,
            windGustsKmh = hour?.windGustsKmh,
            time = hour?.time,
        ),
    )
}
