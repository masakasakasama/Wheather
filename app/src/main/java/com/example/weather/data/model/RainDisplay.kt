package com.example.weather.data.model

import java.time.Instant
import java.time.LocalDateTime

/** Which rain UI is worth showing. With no rain now or ahead, all of it is noise. */
data class RainDisplay(
    /** Rain panel in the hero: raining now, or rain expected within 24 hours. */
    val showPanel: Boolean,
    /** "Now" row: only when it is actually raining now. */
    val showNow: Boolean,
    /** 60-minute nowcast bars: raining now (when it stops) or nowcast predicts rain. */
    val showNowcastStrip: Boolean,
    /** Rain radar map: raining now, or rain expected within [RadarLookAheadHours] hours. */
    val showRadar: Boolean,
    val nextRain: ExpectedPrecipitation?,
)

const val RadarLookAheadHours = 3L

fun WeatherSnapshot.rainDisplay(
    nowMillis: Long = System.currentTimeMillis(),
    now: LocalDateTime = Instant.ofEpochMilli(nowMillis).atZone(forecastZoneId()).toLocalDateTime(),
    /** Latest 5-minute reading; newer than the radar value stored with the forecast. */
    observation: RadarObservation? = null,
): RainDisplay {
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
    return RainDisplay(
        showPanel = rainingNow || next != null,
        showNow = rainingNow,
        showNowcastStrip = radarRaining || nowcastRain,
        showRadar = location.isInJapan() && (rainingNow || nowcastRain || rainSoon),
        nextRain = next,
    )
}
