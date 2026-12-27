package com.example.weather.data.model

import java.time.LocalDate
import java.time.LocalDateTime

/**
 * User-facing summary built from hourly conditions.
 *
 * Open-Meteo's daily weather_code is the most severe condition of the full day.
 * That is useful meteorologically but can be misleading in a consumer UI late in
 * the day (for example, a drizzle that happened in the morning can keep the entire
 * "today" card rainy at 18:00). This presentation model uses remaining hours for
 * today and a representative hourly condition for future days.
 */
data class DayForecastPresentation(
    val weatherCode: Int?,
    val weatherLabel: String,
    val precipitationProbability: Int?,
    val precipitationAmountMm: Double?,
    val isRemainingToday: Boolean,
    val hasBriefPrecipitation: Boolean,
)

/**
 * Converts a raw forecast snapshot into the view that a normal consumer weather app
 * needs at this moment. Past hourly/minutely periods are removed, today's daily card
 * is rebuilt from the remaining hours, and future day codes are made representative
 * instead of blindly using Open-Meteo's "most severe condition of the day" code.
 *
 * This runs after model-verification logic, so trimming old hours does not remove
 * inputs needed by the temperature consensus engine.
 */
fun WeatherSnapshot.applyConsumerForecastProjection(
    now: LocalDateTime = LocalDateTime.now(forecastZoneId()),
): WeatherSnapshot {
    val currentHour = now.withMinute(0).withSecond(0).withNano(0)
    val futureHourly = hourly.filter { hour ->
        runCatching { !LocalDateTime.parse(hour.time).isBefore(currentHour) }.getOrDefault(false)
    }
    val futureMinutely = minutely15.filter { minute ->
        runCatching { LocalDateTime.parse(minute.time).plusMinutes(15).isAfter(now) }.getOrDefault(false)
    }
    val base = copy(hourly = futureHourly, minutely15 = futureMinutely)
        .reconcileCurrentHourWithRadar(now.atZone(forecastZoneId()).toInstant().toEpochMilli())
    val today = now.toLocalDate()
    val projectedDaily = base.daily.map { day ->
        val date = runCatching { LocalDate.parse(day.date) }.getOrNull()
        if (date == null || date.isBefore(today)) {
            day
        } else {
            val presentation = base.presentationForDay(day, now)
            day.copy(
                weatherCode = presentation.weatherCode,
                maxPrecipitationProbability = presentation.precipitationProbability,
                precipitationSumMm = presentation.precipitationAmountMm,
            )
        }
    }
    return base.copy(daily = projectedDaily)
}

fun WeatherSnapshot.presentationForDay(
    day: DailyWeather,
    now: LocalDateTime = LocalDateTime.now(forecastZoneId()),
): DayForecastPresentation {
    val targetDate = runCatching { LocalDate.parse(day.date) }.getOrNull()
    val allHours = hourly
        .mapNotNull { hour ->
            runCatching { LocalDateTime.parse(hour.time) }.getOrNull()?.let { it to hour }
        }
        .filter { (time) -> targetDate == null || time.toLocalDate() == targetDate }
        .sortedBy { (time) -> time }

    val isToday = targetDate != null && targetDate == now.toLocalDate()
    val currentHour = now.withMinute(0).withSecond(0).withNano(0)
    val relevantPairs = if (isToday) {
        allHours.filter { (time) -> !time.isBefore(currentHour) }
            .ifEmpty { allHours.takeLast(1) }
    } else {
        allHours
    }
    val relevantHours = relevantPairs.map { it.second }

    val condition = representativeCondition(
        hours = relevantHours,
        fallbackCode = day.weatherCode,
    )
    val hourlyProbabilities = relevantHours.mapNotNull { it.precipitationProbability }
    val probability = if (isToday) {
        hourlyProbabilities.maxOrNull()
    } else {
        representativeDailyProbability(hourlyProbabilities, day.maxPrecipitationProbability)
    }
    val hourlyAmounts = relevantHours.mapNotNull { PrecipitationPolicy.normalizeAmount(it.precipitationMm) }
    val hourlyAmount = hourlyAmounts.takeIf { it.isNotEmpty() }?.sum()
    // A complete day of hourly amounts matches the period-start hours shown to the user.
    val amount = if (isToday || (relevantHours.size == 24 && hourlyAmounts.size == 24)) {
        hourlyAmount
    } else {
        day.precipitationSumMm ?: hourlyAmount
    }

    return DayForecastPresentation(
        weatherCode = condition.primaryCode,
        weatherLabel = condition.label,
        precipitationProbability = probability,
        precipitationAmountMm = amount,
        isRemainingToday = isToday,
        hasBriefPrecipitation = condition.hasBriefPrecipitation,
    )
}

private data class RepresentativeCondition(
    val primaryCode: Int?,
    val label: String,
    val hasBriefPrecipitation: Boolean,
)

private fun representativeCondition(
    hours: List<HourlyWeather>,
    fallbackCode: Int?,
): RepresentativeCondition {
    if (hours.isEmpty()) {
        return RepresentativeCondition(fallbackCode, weatherLabel(fallbackCode), false)
    }

    val codedHours = hours.filter { it.weatherCode != null }
    if (codedHours.isEmpty()) {
        return RepresentativeCondition(fallbackCode, weatherLabel(fallbackCode), false)
    }

    val wetHours = codedHours.filter { it.weatherCode.isWetConditionCode() }
    val dryHours = codedHours.filterNot { it.weatherCode.isWetConditionCode() }
    val measurableWetHours = wetHours.filter {
        PrecipitationPolicy.isMeasurable(it.precipitationMm)
    }
    val maxProbability = hours.mapNotNull { it.precipitationProbability }.maxOrNull() ?: 0
    val totalAmount = hours.mapNotNull { PrecipitationPolicy.normalizeAmount(it.precipitationMm) }.sum()
    val hasThunder = wetHours.any { isThunderCode(it.weatherCode) }
    val wetShare = measurableWetHours.size.toDouble() / codedHours.size.coerceAtLeast(1)

    // A daily card should describe the dominant experience, not the worst single hour.
    // Brief light rain stays secondary (for example "くもり、一時雨"). Rain becomes
    // the primary condition only when it is sustained, materially accumulates, covers
    // a large share of the remaining day, or includes thunder.
    val significantWet = hasThunder ||
        totalAmount >= 5.0 ||
        wetShare >= 0.45 ||
        (measurableWetHours.size >= 4 && wetShare >= 0.25) ||
        (measurableWetHours.size >= 3 && wetShare >= 0.20 && maxProbability >= 70 && totalAmount >= 1.0)

    val selectedScene = when {
        significantWet -> selectScene(wetHours)
        dryHours.isNotEmpty() -> selectScene(dryHours)
        else -> selectScene(codedHours)
    }
    val primaryCode = preferredCode(selectedScene)
        ?: codedHours.firstOrNull { conditionScene(it.weatherCode) == selectedScene }?.weatherCode
        ?: fallbackCode

    val briefWetScene = if (!significantWet && wetHours.isNotEmpty()) selectScene(wetHours) else null
    val briefCode = preferredCode(briefWetScene)
    val baseLabel = weatherLabel(primaryCode)
    val label = if (briefWetScene != null && briefCode != null) {
        "$baseLabel、一時${weatherLabel(briefCode)}"
    } else {
        baseLabel
    }

    return RepresentativeCondition(
        primaryCode = primaryCode,
        label = label,
        hasBriefPrecipitation = briefWetScene != null,
    )
}

private fun representativeDailyProbability(probabilities: List<Int>, fallback: Int?): Int? {
    if (probabilities.isEmpty()) return fallback
    val sorted = probabilities.sorted()
    val index = ((sorted.lastIndex * 3) / 4).coerceIn(0, sorted.lastIndex)
    return sorted[index]
}

private fun selectScene(hours: List<HourlyWeather>): WeatherScene {
    val counts = hours.groupingBy { conditionScene(it.weatherCode) }.eachCount()
    return counts.entries
        .sortedWith(
            compareByDescending<Map.Entry<WeatherScene, Int>> { it.value }
                .thenByDescending { scenePriority(it.key) },
        )
        .firstOrNull()
        ?.key
        ?: WeatherScene.UNKNOWN
}

/** Snow showers count as snow when hours are grouped into a day's condition. */
private fun conditionScene(code: Int?): WeatherScene = weatherScene(code).let {
    if (it == WeatherScene.SNOW_SHOWER) WeatherScene.SNOW else it
}

private fun scenePriority(scene: WeatherScene): Int = when (scene) {
    WeatherScene.STORM -> 90
    WeatherScene.SNOW, WeatherScene.SNOW_SHOWER -> 80
    WeatherScene.RAIN -> 70
    WeatherScene.SHOWER -> 65
    WeatherScene.DRIZZLE -> 60
    WeatherScene.FOG -> 50
    WeatherScene.CLOUDY -> 40
    WeatherScene.PARTLY -> 30
    WeatherScene.CLEAR -> 20
    WeatherScene.UNKNOWN -> 0
}

private fun preferredCode(scene: WeatherScene?): Int? = when (scene) {
    WeatherScene.CLEAR -> 0
    WeatherScene.PARTLY -> 2
    WeatherScene.CLOUDY -> 3
    WeatherScene.FOG -> 45
    WeatherScene.DRIZZLE -> 53
    WeatherScene.RAIN -> 63
    WeatherScene.SNOW, WeatherScene.SNOW_SHOWER -> 73
    WeatherScene.SHOWER -> 81
    WeatherScene.STORM -> 95
    WeatherScene.UNKNOWN, null -> null
}
