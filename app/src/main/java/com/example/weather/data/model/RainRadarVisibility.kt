package com.example.weather.data.model

import java.time.Instant
import java.time.LocalDateTime

private const val RadarLookAheadHours = 3L

/** Rain radar map: raining now, or rain expected within [RadarLookAheadHours] hours. */
fun WeatherSnapshot.showsRainRadar(
    nowMillis: Long = System.currentTimeMillis(),
    now: LocalDateTime = Instant.ofEpochMilli(nowMillis).atZone(forecastZoneId()).toLocalDateTime(),
    /** Latest 5-minute reading; newer than the radar value stored with the forecast. */
    observation: RadarObservation? = null,
): Boolean {
    val condition = currentCondition(nowMillis, observation)
    val radarRaining = condition.rain == RainNow.RAINING
    val nowcastRain = freshRadarNowcast(nowMillis)?.outlook(nowMillis)?.firstRain != null
    val expected = nextExpectedPrecipitation(maxHours = 24, now = now, nowMillis = nowMillis)
    // A dry observation overrules a "raining now" from the model or an older reading.
    val next = expected?.takeUnless { condition.rain == RainNow.DRY && it.isCurrent }
    val rainingNow = radarRaining || (condition.rain == RainNow.UNKNOWN && next?.isCurrent == true)
    val rainSoon = next != null && runCatching {
        !LocalDateTime.parse(next.time).isAfter(now.plusHours(RadarLookAheadHours))
    }.getOrDefault(false)
    return location.isInJapan() && (rainingNow || nowcastRain || rainSoon)
}
