package com.example.weather.ui.home

import com.example.weather.data.model.CurrentCondition
import com.example.weather.data.model.RainNow
import com.example.weather.data.model.WeatherSnapshot
import com.example.weather.data.model.forecastDays
import com.example.weather.data.model.fromHourOf
import com.example.weather.data.model.hasRain
import com.example.weather.data.model.isSnowCode
import com.example.weather.data.model.isWetConditionCode
import com.example.weather.data.model.parseForecastTime
import com.example.weather.data.model.startOfHour
import com.example.weather.data.model.weatherScene
import com.example.weather.ui.sky.isSnow
import com.example.weather.ui.sky.nightAt
import java.time.LocalDateTime

internal data class HourlyColumn(
    val clockLabel: String,
    val isNow: Boolean,
    val weatherCode: Int?,
    val night: Boolean,
    val temperatureC: Double?,
    val probabilityLabel: String,
    val amountLabel: String,
    val wet: Boolean,
    val windLabel: String = "--",
    val strongWind: Boolean = false,
)

internal data class HourlyStrip(val columns: List<HourlyColumn>, val showAmount: Boolean, val subtitle: String)

/**
 * The next 24 hours from [now]'s hour on, with the observation laid over the current column.
 * [fetchedText] replaces the model subtitle when the forecast is not current.
 */
internal fun hourlyStrip(
    snapshot: WeatherSnapshot,
    now: LocalDateTime,
    condition: CurrentCondition?,
    fetchedText: String? = null,
): HourlyStrip {
    val hourStart = now.startOfHour()
    val currentHourKey = snapshot.hourly.firstOrNull { hour ->
        parseForecastTime(hour.time) == hourStart
    }?.time
    val hours = snapshot.hourly.fromHourOf(now).take(24)
    val showAmount = hours.any {
        (it.precipitationMm ?: 0.0) > 0.0 || weatherScene(it.weatherCode).let { s -> s.hasRain || s.isSnow }
    }
    // With a radar reading, the "今" column shows what is observed instead of the forecast.
    val observed = condition?.takeIf { it.rain != RainNow.UNKNOWN }
    val days = snapshot.forecastDays().associateBy { it.date }
    val columns = hours.map { hour ->
        val isNow = hour.time == currentHourKey
        val current = observed?.takeIf { isNow }
        val local = if (isNow) now else LocalDateTime.parse(hour.time)
        val day = days[local.toLocalDate().toString()]
        val amount = hour.precipitationMm
        HourlyColumn(
            clockLabel = hourLabel(hour.time),
            isNow = isNow,
            weatherCode = if (current != null) current.weatherCode else hour.weatherCode,
            night = nightAt(local.toLocalTime(), day?.sunrise, day?.sunset),
            // Observed where there is a station; it never decides the icon, and radar cannot tell rain from snow.
            temperatureC = snapshot.current.temperatureC?.takeIf { isNow } ?: hour.temperatureC,
            probabilityLabel = if (current != null) "実測" else {
                HomePresentation.hourlyProbabilityLabel(hour.precipitationProbability)
            },
            amountLabel = if (current != null) observedAmountLabel(current) else {
                hourlyAmountLabel(amount, wetCondition = hour.weatherCode.isWetConditionCode())
            },
            wet = if (current != null) current.rain == RainNow.RAINING else amount != null && amount > 0.0,
            windLabel = windLabel(snapshot.current.windSpeedKmh?.takeIf { isNow } ?: hour.windSpeedKmh),
            strongWind = isStrongWind(snapshot.current.windSpeedKmh?.takeIf { isNow } ?: hour.windSpeedKmh),
        )
    }
    val observedAt = observed?.observedAtMillis?.takeIf { hours.firstOrNull()?.time == currentHourKey }
    val subtitle = observedAt?.let { "今は実測 ${zoneClockText(it, snapshot)}・以降は予報" } ?: fetchedText ?: "地点モデル"
    return HourlyStrip(columns, showAmount, subtitle)
}

private fun observedAmountLabel(observed: CurrentCondition): String = when {
    observed.rain != RainNow.RAINING -> "雨なし"
    isSnowCode(observed.weatherCode) -> "雪あり"
    else -> "雨あり"
}
