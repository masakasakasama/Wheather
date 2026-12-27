package com.example.weather.data.model

import java.time.Instant
import java.time.OffsetDateTime
import kotlin.math.asin
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** One reading of the German Weather Service (DWD) radar composite via Bright Sky. */
data class DwdRadarReading(
    val precipitation: RadarPrecipitation,
    val nowcast: RadarNowcast?,
    /** Not raining at the point, but the newest observed frame has echo around it. */
    val nearbyEcho: Boolean,
) {
    fun toObservation(): RadarObservation {
        val observedAt = precipitation.observedAtMillis
        return when {
            precipitation.isRaining() -> RadarObservation(
                observedAt, RadarEcho.AT_POINT, precipitation.intensityLowerBoundMmPerHour, raining = true,
            )
            nearbyEcho -> RadarObservation(observedAt, RadarEcho.NEARBY)
            else -> RadarObservation(observedAt, RadarEcho.NOT_DETECTED)
        }
    }
}

@Serializable
private data class DwdRadarResponse(val radar: List<DwdRadarRecord>)

@Serializable
private data class DwdRadarRecord(
    val timestamp: String,
    val source: String,
    /** Rows of grid values in 0.01 mm per 5 minutes. */
    @SerialName("precipitation_5") val precipitation5: List<List<Int?>>,
)

private data class DwdFrame(val time: Instant, val observed: Boolean, val values: List<Int>) {
    val median: Int? = values.takeIf { it.size >= MinimumFrameValues }?.sorted()?.let { it[it.size / 2] }
}

private const val MinimumFrameValues = 5
private const val MinimumRainMean = 4.0
private const val MinimumEchoValue = 4
private const val HundredthsPer5MinutesToMmPerHour = 0.12
private const val FrameSeconds = 5 * 60L
private const val NowcastSeconds = 60 * 60L
private const val MaxDwdNowcastSteps = 12

/**
 * Rain rule, calibrated on 129 German stations / 3391 ten-minute gauge readings: "any echo"
 * gives 67% false alarms; this rule (mean of the grid medians of the last two frames >= 4
 * and the latest median >= 1) gives 16% false alarms with a 67% hit rate.
 *
 * Returns null when either frame is missing or unusable: unknown is never dry.
 */
private fun Map<Instant, DwdFrame>.intensityAt(time: Instant): Double? {
    val latest = this[time]?.median ?: return null
    val previous = this[time.minusSeconds(FrameSeconds)]?.median ?: return null
    val mean = (previous + latest) / 2.0
    return if (mean >= MinimumRainMean && latest >= 1) mean * HundredthsPer5MinutesToMmPerHour else 0.0
}

internal fun parseDwdRadar(json: Json, body: String, nowMillis: Long): DwdRadarReading? = runCatching {
    val frames = json.decodeFromString<DwdRadarResponse>(body).radar.map { record ->
        val time = OffsetDateTime.parse(record.timestamp).toInstant()
        DwdFrame(
            time = time,
            observed = time == OffsetDateTime.parse(record.source.substringAfterLast("::")).toInstant(),
            values = record.precipitation5.flatten().filterNotNull(),
        )
    }.associateBy { it.time }

    val latest = frames.values
        .filter { it.observed && it.time.toEpochMilli() <= nowMillis }
        .maxByOrNull { it.time }
        ?: return@runCatching null
    val intensity = frames.intensityAt(latest.time) ?: return@runCatching null
    val precipitation = RadarPrecipitation(intensity, latest.time.toEpochMilli())

    val steps = frames.keys
        .filter { it.isAfter(latest.time) && !it.isAfter(latest.time.plusSeconds(NowcastSeconds)) }
        .sorted()
        .take(MaxDwdNowcastSteps)
        .map { RadarNowcastStep(it.toEpochMilli(), frames.intensityAt(it)) }

    DwdRadarReading(
        precipitation = precipitation,
        nowcast = steps.takeIf { it.isNotEmpty() }?.let { RadarNowcast(latest.time.toEpochMilli(), it) },
        nearbyEcho = !precipitation.isRaining() && latest.values.any { it >= MinimumEchoValue },
    )
}.getOrNull()

/** DWD radar sites as (latitude, longitude). */
private val DwdRadarSites = listOf(
    53.564 to 6.748, 54.004 to 10.047, 51.125 to 13.769, 49.541 to 12.403, 53.339 to 7.024,
    51.406 to 6.967, 47.874 to 8.004, 51.311 to 8.802, 52.460 to 9.694, 50.500 to 11.135,
    48.042 to 10.219, 50.110 to 6.548, 49.985 to 8.713, 52.649 to 13.858, 54.176 to 12.058,
    48.175 to 12.102, 48.585 to 9.783, 52.160 to 11.176,
)

private const val DwdRadarRangeKm = 150.0
private const val EarthRadiusKm = 6371.0

/**
 * Outside the composite the API returns 0 rather than an error, so this gate is what keeps a
 * false "dry" away. The device location has no country code, hence the distance check.
 */
fun WeatherLocation.isCoveredByDwdRadar(): Boolean {
    val code = countryCode?.trim()
    if (code.equals("DE", ignoreCase = true)) return true
    if (code.equals("JP", ignoreCase = true)) return false
    return DwdRadarSites.any { (lat, lon) -> distanceKm(latitude, longitude, lat, lon) <= DwdRadarRangeKm }
}

fun WeatherLocation.hasRainRadar(): Boolean = isInJapan() || isCoveredByDwdRadar()

fun WeatherLocation.radarProviderName(): String? = when {
    isInJapan() -> "気象庁"
    isCoveredByDwdRadar() -> "ドイツ気象局"
    else -> null
}

private fun distanceKm(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
    val halfLat = Math.toRadians(lat2 - lat1) / 2
    val halfLon = Math.toRadians(lon2 - lon1) / 2
    val h = sin(halfLat).pow(2) +
        cos(Math.toRadians(lat1)) * cos(Math.toRadians(lat2)) * sin(halfLon).pow(2)
    return 2 * EarthRadiusKm * asin(sqrt(h.coerceIn(0.0, 1.0)))
}
