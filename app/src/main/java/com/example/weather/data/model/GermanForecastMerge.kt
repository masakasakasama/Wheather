package com.example.weather.data.model

import java.time.ZoneId
import kotlin.math.max
import kotlin.math.min

/** What the forecast label says when rain was merged. */
internal const val GERMAN_RAIN_SOURCE = "雨: ドイツ気象局 地点予報 + Open-Meteo"

private const val WET_PROBABILITY_PERCENT = 35
private const val MAX_REDISTRIBUTION = 1.5
private const val HOUR_MILLIS = 60 * 60 * 1000L

/** Whether any of the snapshot's hours has a station chance of rain. */
internal fun GermanStationForecast.coversRain(snapshot: WeatherSnapshot): Boolean {
    val zone = snapshot.forecastZoneId()
    return snapshot.hourly.any { rainForHour(it, zone) != null }
}

/** The app's hour H starts at H; MOSMIX stamps the same hour with its end, H+1. */
private fun GermanStationForecast.rainForHour(hour: HourlyWeather, zone: ZoneId): StationRain? {
    val start = epochMillis(hour.time, zone) ?: return null
    return rain(start + HOUR_MILLIS)
}

private fun epochMillis(time: String, zone: ZoneId): Long? =
    parseForecastTime(time)?.atZone(zone)?.toInstant()?.toEpochMilli()

/**
 * Rain of the hourly and daily forecast, decided by the stations' chance of rain. The
 * uncalibrated 15-minute steps of a decided hour are dropped, so that they cannot announce
 * rain the hour does not have. Current values, hours MOSMIX does not reach and hours whose
 * thunder or freezing-rain code is kept stay as they are, with their steps.
 */
internal fun WeatherSnapshot.mergeGermanRain(stations: GermanStationForecast): WeatherSnapshot {
    val zone = forecastZoneId()
    val merged = hourly.map { mergeHour(it, stations.rainForHour(it, zone)) }
    val mergedByDay = merged.groupBy { it.hour.time.take(10) }
    val redistributed = mergedByDay.mapValues { (_, hours) -> redistribute(hours) }
    val daily = daily.map { day ->
        val hours = mergedByDay[day.date] ?: return@map day
        if (!hours.all { it.covered }) return@map day
        val result = redistributed.getValue(day.date)
        val amounts = result.mapNotNull { it.precipitationMm }
        day.copy(
            maxPrecipitationProbability = result.mapNotNull { it.precipitationProbability }.maxOrNull(),
            precipitationSumMm = if (amounts.isEmpty()) null else amounts.sum(),
        )
    }
    val decidedStarts = merged.filter { it.decided }.mapNotNull { epochMillis(it.hour.time, zone) }
    val steps = minutely15.filterNot { step ->
        val time = epochMillis(step.time, zone) ?: return@filterNot false
        decidedStarts.any { start -> time >= start && time < start + HOUR_MILLIS }
    }
    return copy(
        minutely15 = steps,
        hourly = hourly.map { it.time.take(10) }.distinct().flatMap(redistributed::getValue),
        daily = daily,
    ).enforcePrecipitationConsistency()
}

private class MergedHour(
    val hour: HourlyWeather,
    val covered: Boolean,
    /** The stations' chance of rain replaced the model's rain. */
    val decided: Boolean = covered,
    val wet: Boolean = false,
    /** Amount taken away because the hour was judged dry. */
    val removedMm: Double = 0.0,
)

private fun mergeHour(hour: HourlyWeather, rain: StationRain?): MergedHour {
    if (rain == null) return MergedHour(hour, covered = false)
    val wet = rain.probabilityPercent >= WET_PROBABILITY_PERCENT
    val code = hour.weatherCode
    // Dangerous even when unlikely.
    if (!wet && (isThunderCode(code) || isFreezingRainCode(code))) return MergedHour(hour, covered = true, decided = false)
    val amounts = listOfNotNull(hour.precipitationMm, rain.amountMm)
    val mean = if (amounts.isEmpty()) null else amounts.average()
    if (!wet) {
        return MergedHour(
            hour.copy(
                precipitationProbability = rain.probabilityPercent,
                precipitationMm = 0.0,
                weatherCode = if (code.isWetConditionCode()) cloudCode(rain.cloudPercent) else code,
            ),
            covered = true,
            removedMm = mean ?: 0.0,
        )
    }
    val amount = max(mean ?: 0.0, MEASURABLE_PRECIPITATION_MM)
    return MergedHour(
        hour.copy(
            precipitationProbability = rain.probabilityPercent,
            precipitationMm = amount,
            weatherCode = code.takeIf { it.isWetConditionCode() }
                ?: rain.weatherCode.takeIf { it.isWetConditionCode() }
                ?: codeFromTemperature(hour.temperatureC, amount),
        ),
        covered = true,
        wet = true,
    )
}

/** Gives the amounts of hours turned dry to the day's wet hours, so the total is not lost. */
private fun redistribute(hours: List<MergedHour>): List<HourlyWeather> {
    val wetSum = hours.filter { it.wet }.sumOf { it.hour.precipitationMm ?: 0.0 }
    val removed = hours.sumOf { it.removedMm }
    val factor = if (wetSum > 0.0) min(MAX_REDISTRIBUTION, (wetSum + removed) / wetSum) else 1.0
    return hours.map { merged ->
        if (!merged.wet) {
            merged.hour
        } else {
            merged.hour.copy(precipitationMm = merged.hour.precipitationMm?.times(factor))
        }
    }
}

private fun cloudCode(cloudPercent: Double?): Int = when {
    cloudPercent == null -> 3
    cloudPercent < 12.5 -> 0
    cloudPercent < 37.5 -> 1
    cloudPercent < 75.0 -> 2
    else -> 3
}

private fun codeFromTemperature(temperatureC: Double?, amountMm: Double): Int = when {
    temperatureC != null && temperatureC <= 0.5 -> 71
    amountMm >= 7.6 -> 65
    amountMm >= 2.5 -> 63
    else -> 61
}
