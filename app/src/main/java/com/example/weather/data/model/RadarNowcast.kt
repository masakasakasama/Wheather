package com.example.weather.data.model

import kotlinx.serialization.Serializable

/**
 * JMA high-resolution precipitation nowcast (高解像度降水ナウキャスト) forecast frames for
 * one location: radar extrapolation in 5-minute steps up to 60 minutes ahead. For
 * "will it start raining within the hour" it is far more reliable than NWP models,
 * which cannot place individual showers to the minute or kilometre.
 */
@Serializable
data class RadarNowcast(
    val baseTimeMillis: Long,
    val steps: List<RadarNowcastStep>,
)

/** [intensityLowerBoundMmPerHour] is null when the tile for that step could not be read. */
@Serializable
data class RadarNowcastStep(
    val validAtMillis: Long,
    val intensityLowerBoundMmPerHour: Double?,
)

private const val NowcastFreshnessMillis = 15 * 60 * 1000L

fun WeatherSnapshot.freshRadarNowcast(nowMillis: Long = System.currentTimeMillis()): RadarNowcast? =
    radarNowcast?.takeIf { nowcast ->
        nowMillis - nowcast.baseTimeMillis in 0..NowcastFreshnessMillis &&
            nowcast.steps.any { it.intensityLowerBoundMmPerHour != null }
    }

/** What the nowcast says about the period from now until the end of its reliable coverage. */
data class NowcastOutlook(
    /** First future step with measurable rain, or null when the covered period is dry. */
    val firstRain: RadarNowcastStep?,
    /** Last moment the nowcast covers without a gap; model data is used only after this. */
    val coveredUntilMillis: Long,
)

/**
 * Walks the future steps in time order. Coverage stops at the first unreadable step, so
 * a missing tile is never treated as "dry".
 */
fun RadarNowcast.outlook(nowMillis: Long): NowcastOutlook? {
    var coveredUntil: Long? = null
    for (step in steps.sortedBy { it.validAtMillis }) {
        if (step.validAtMillis <= nowMillis) continue
        val intensity = step.intensityLowerBoundMmPerHour ?: break
        if (PrecipitationPolicy.isMeasurable(intensity)) {
            return NowcastOutlook(firstRain = step, coveredUntilMillis = step.validAtMillis)
        }
        coveredUntil = step.validAtMillis
    }
    return coveredUntil?.let { NowcastOutlook(firstRain = null, coveredUntilMillis = it) }
}
