package com.example.weather.data.model

import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

internal const val LIVE_RADAR_INTERVAL_MILLIS = 5 * 60_000L
private const val LIVE_RADAR_FRESH_MILLIS = 10 * 60_000L
private val observationClock = DateTimeFormatter.ofPattern("HH:mm")
private val TokyoClockZone = ZoneId.of("Asia/Tokyo")
private val BerlinClockZone = ZoneId.of("Europe/Berlin")

enum class RadarEcho { AT_POINT, NEARBY, NOT_DETECTED }

data class RadarObservation(
    val observedAtMillis: Long,
    val echo: RadarEcho,
    val pointIntensity: Double? = null,
    /** Whether this reading counts as rain at the point; a lone weak echo does not. */
    val raining: Boolean = echo == RadarEcho.AT_POINT && (pointIntensity ?: 0.0) >= 1.0,
) {
    fun isFresh(nowMillis: Long): Boolean =
        observedAtMillis > 0 && nowMillis - observedAtMillis in 0..LIVE_RADAR_FRESH_MILLIS

    fun clockText(zone: ZoneId = TokyoClockZone): String =
        observationClock.withZone(zone).format(Instant.ofEpochMilli(observedAtMillis))

    fun title(): String = when (echo) {
        RadarEcho.AT_POINT -> RadarPrecipitation(pointIntensity ?: 0.0, observedAtMillis).intensityLabel()
        RadarEcho.NEARBY -> "近くに雨雲"
        RadarEcho.NOT_DETECTED -> "レーダーに雨雲の反応なし"
    }
}

data class LiveRadar(
    val location: WeatherLocation,
    val observation: RadarObservation? = null,
    val failed: Boolean = false,
) {
    fun freshObservation(nowMillis: Long): RadarObservation? =
        observation?.takeIf { it.isFresh(nowMillis) }

    fun statusText(nowMillis: Long): String {
        val observed = observation
        val provider = location.radarProviderName().orEmpty()
        val zone = if (location.isInJapan()) TokyoClockZone else BerlinClockZone
        return when {
            observed == null && !failed -> "${provider}レーダーを確認中"
            observed == null -> "レーダー観測を取得できません"
            !observed.isFresh(nowMillis) -> "最新観測なし（前回 ${observed.clockText(zone)}）"
            failed -> "更新できません（${observed.clockText(zone)} 観測）"
            else -> "$provider ${observed.clockText(zone)} 観測"
        }
    }

    internal fun updated(next: RadarObservation?, nowMillis: Long): LiveRadar {
        if (next == null || next.observedAtMillis !in 1..nowMillis ||
            observation?.let { next.observedAtMillis < it.observedAtMillis } == true
        ) return copy(failed = true)
        return copy(observation = next, failed = false)
    }
}

internal fun observedRadarEcho(samples: List<RadarPixelSample>, observedAtMillis: Long): RadarObservation? {
    // The actual point must be covered. An unknown centre is not a dry observation,
    // even if the surrounding pixels happen to be recognised.
    val point = samples.firstOrNull { it.dx == 0 && it.dy == 0 }
        ?.intensityLowerBoundMmPerHour ?: return null
    val raining = (representativeRadarIntensity(samples) ?: 0.0) > 0.0
    if (PrecipitationPolicy.isMeasurable(point)) {
        return RadarObservation(observedAtMillis, RadarEcho.AT_POINT, point, raining)
    }
    val wetNeighbours = samples.count {
        (it.dx != 0 || it.dy != 0) && PrecipitationPolicy.isMeasurable(it.intensityLowerBoundMmPerHour)
    }
    return when {
        wetNeighbours > 0 -> RadarObservation(observedAtMillis, RadarEcho.NEARBY, raining = raining)
        samples.count { it.intensityLowerBoundMmPerHour != null } >= 5 ->
            RadarObservation(observedAtMillis, RadarEcho.NOT_DETECTED, raining = raining)
        else -> null
    }
}
