package com.example.weather.data.model

import java.time.Instant
import java.time.LocalDateTime
import java.time.temporal.ChronoUnit

enum class RainNow { RAINING, DRY, UNKNOWN }

/** The single answer to "what is the weather right now, and is it raining?". */
data class CurrentCondition(
    val weatherCode: Int?,
    val rain: RainNow,
    val rateMmPerHour: Double?,
    /** Radar observation time; null when [rain] is [RainNow.UNKNOWN]. */
    val observedAtMillis: Long?,
)

private const val NowcastHourEndToleranceMillis = 10 * 60 * 1000L

internal fun isSnowCode(code: Int?): Boolean = when (code) {
    71, 73, 75, 77, 85, 86 -> true
    else -> false
}

internal fun isSnowOrThunderCode(code: Int?): Boolean = isSnowCode(code) || code == 95 || code == 96 || code == 99

private fun isLiquidCode(code: Int?): Boolean =
    code != null && (code in 51..57 || code in 61..67 || code in 80..82)

fun WeatherSnapshot.currentCondition(
    nowMillis: Long = System.currentTimeMillis(),
    observation: RadarObservation? = null,
): CurrentCondition {
    // Not isFresh (10 min): with 5-minute polls of frames published ~2 minutes late, a reading
    // can be ~12 minutes old before it is replaced, and model rain would flicker back.
    val live = observation?.takeIf {
        it.observedAtMillis > 0 && nowMillis - it.observedAtMillis in 0..RadarFreshnessMillis
    }
    val stored = freshRadarPrecipitation(nowMillis)
    return when {
        live != null && (stored == null || live.observedAtMillis >= stored.observedAtMillis) ->
            observedCondition(live.raining, live.pointIntensity, live.observedAtMillis)
        stored != null -> observedCondition(
            stored.isRaining(), stored.intensityLowerBoundMmPerHour, stored.observedAtMillis,
        )
        // Without an observation, a rain code needs a measurable model amount to back it.
        else -> CurrentCondition(
            weatherCode = if (
                isLiquidCode(current.weatherCode) && !PrecipitationPolicy.isMeasurable(current.precipitationMm)
            ) dryCurrentFallbackCode() else current.weatherCode,
            rain = RainNow.UNKNOWN,
            rateMmPerHour = null,
            observedAtMillis = null,
        )
    }
}

private fun WeatherSnapshot.observedCondition(
    raining: Boolean,
    rate: Double?,
    observedAtMillis: Long,
): CurrentCondition {
    if (!raining) {
        val code = if (current.weatherCode.isWetConditionCode()) dryCurrentFallbackCode() else current.weatherCode
        return CurrentCondition(code, RainNow.DRY, 0.0, observedAtMillis)
    }
    val temperature = current.temperatureC
    // Radar measures intensity, not phase: trust the model for snow and thunder.
    val code = when {
        isSnowOrThunderCode(current.weatherCode) -> current.weatherCode
        temperature != null && temperature <= 0.0 -> 73
        (rate ?: 0.0) < 1.0 -> 61
        (rate ?: 0.0) < 10.0 -> 63
        else -> 65
    }
    return CurrentCondition(code, RainNow.RAINING, rate, observedAtMillis)
}

/** Lets a fresh radar reading (and nowcast) correct the forecast for the hour in progress. */
fun WeatherSnapshot.reconcileCurrentHourWithRadar(nowMillis: Long): WeatherSnapshot {
    val radar = freshRadarPrecipitation(nowMillis) ?: return this
    val zone = forecastZoneId()
    val hourStart = Instant.ofEpochMilli(nowMillis).atZone(zone)
        .truncatedTo(ChronoUnit.HOURS)
    val localHourStart = hourStart.toLocalDateTime()
    fun updateCurrentHour(change: (HourlyWeather) -> HourlyWeather) = copy(
        hourly = hourly.map { hour ->
            if (runCatching { LocalDateTime.parse(hour.time) == localHourStart }.getOrDefault(false)) change(hour) else hour
        },
    )

    if (radar.isRaining()) {
        val rainingCode = currentCondition(nowMillis).weatherCode
        return updateCurrentHour {
            if (it.weatherCode.isWetConditionCode()) it else it.copy(weatherCode = rainingCode)
        }
    }

    val outlook = freshRadarNowcast(nowMillis)?.outlook(nowMillis) ?: return this
    val hourEnd = hourStart.plusHours(1).toInstant().toEpochMilli()
    val rainBeforeHourEnd = outlook.firstRain?.let { it.validAtMillis <= hourEnd } == true
    if (rainBeforeHourEnd || outlook.coveredUntilMillis < hourEnd - NowcastHourEndToleranceMillis) return this
    return updateCurrentHour {
        it.copy(
            precipitationMm = 0.0,
            precipitationProbability = null,
            weatherCode = if (it.weatherCode.isWetConditionCode()) 3 else it.weatherCode,
        )
    }
}
