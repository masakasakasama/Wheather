package com.example.weather.data.model

import java.time.OffsetDateTime
import kotlin.math.abs
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

// Choosing among the stations Bright Sky reports: which ones to forecast from, which one measured.

private const val MAX_STATIONS = 3
private const val MAX_FORECAST_HEIGHT_DIFFERENCE_M = 150.0
/** A station that is still forecast reaches days ahead; withdrawn ones stay listed with an old end. */
private const val MIN_FORECAST_REMAINING_MILLIS = 5 * 24 * 60 * 60 * 1000L
private const val MAX_MEASUREMENT_DISTANCE_KM = 15.0
private const val MAX_MEASUREMENT_HEIGHT_DIFFERENCE_M = 100.0
/** Reports come every 30 minutes. */
internal const val MAX_DWD_OBSERVATION_AGE_MILLIS = 50 * 60 * 1000L
private const val MAX_CLOCK_SKEW_MILLIS = 5 * 60 * 1000L
private val StationIdPattern = Regex("[A-Z0-9]+")

@Serializable
internal data class BrightSkySource(
    val id: Int,
    @SerialName("dwd_station_id") val dwdStationId: String? = null,
    @SerialName("wmo_station_id") val wmoStationId: String? = null,
    @SerialName("observation_type") val observationType: String? = null,
    val height: Double? = null,
    @SerialName("station_name") val stationName: String? = null,
    @SerialName("last_record") val lastRecord: String? = null,
    /** Metres from the requested point. */
    val distance: Double? = null,
)

@Serializable
internal data class BrightSkySources(val sources: List<BrightSkySource> = emptyList())

@Serializable
internal data class BrightSkyCurrentWeather(
    val weather: BrightSkyReading,
    val sources: List<BrightSkySource> = emptyList(),
)

@Serializable
internal data class BrightSkyReading(
    @SerialName("source_id") val sourceId: Int,
    val timestamp: String,
    val temperature: Double? = null,
    /** Elements taken from another station than [sourceId]. */
    @SerialName("fallback_source_ids") val fallbackSourceIds: Map<String, Int> = emptyMap(),
)

/** The nearest stations to take MOSMIX from. An unknown [elevationM] skips the height rule. */
internal fun selectForecastStations(
    sources: BrightSkySources,
    elevationM: Double?,
    nowMillis: Long,
): List<GermanStation> = sources.sources
    .mapNotNull { source ->
        if (source.observationType != "forecast") return@mapNotNull null
        // The ID goes into a URL.
        val id = source.wmoStationId?.takeIf { StationIdPattern.matches(it) } ?: return@mapNotNull null
        val end = source.lastRecord?.toInstantMillis() ?: return@mapNotNull null
        if (end <= nowMillis + MIN_FORECAST_REMAINING_MILLIS) return@mapNotNull null
        if (heightDiffers(source.height, elevationM, MAX_FORECAST_HEIGHT_DIFFERENCE_M)) return@mapNotNull null
        val distance = source.distance ?: return@mapNotNull null
        GermanStation(id, source.height, distance / 1000.0)
    }
    .sortedBy { it.distanceKm }
    .distinctBy { it.id }
    .take(MAX_STATIONS)

/** The measured temperature, or null when its station does not stand for the place. */
internal fun selectGermanObservation(
    response: BrightSkyCurrentWeather,
    elevationM: Double?,
    nowMillis: Long,
): TemperatureObservation? {
    val reading = response.weather
    val measured = reading.temperature?.takeIf { it.isFinite() } ?: return null
    val sourceId = reading.fallbackSourceIds["temperature"] ?: reading.sourceId
    val source = response.sources.firstOrNull { it.id == sourceId } ?: return null
    val distanceKm = source.distance?.div(1000.0) ?: return null
    if (distanceKm > MAX_MEASUREMENT_DISTANCE_KM) return null
    if (heightDiffers(source.height, elevationM, MAX_MEASUREMENT_HEIGHT_DIFFERENCE_M)) return null
    val observedAt = reading.timestamp.toInstantMillis() ?: return null
    if (nowMillis - observedAt !in -MAX_CLOCK_SKEW_MILLIS..MAX_DWD_OBSERVATION_AGE_MILLIS) return null
    val adjustment = if (source.height != null && elevationM != null) {
        LAPSE_RATE_C_PER_M * (source.height - elevationM)
    } else {
        0.0
    }
    val station = source.dwdStationId ?: source.wmoStationId ?: source.id.toString()
    return TemperatureObservation(
        temperatureC = measured + adjustment,
        stationId = "dwd:$station",
        stationName = source.stationName?.takeIf { it.isNotBlank() } ?: station,
        distanceKm = distanceKm,
        observedAtMillis = observedAt,
        provider = DWD_PROVIDER,
        measuredC = measured,
    )
}

private fun heightDiffers(stationM: Double?, placeM: Double?, limitM: Double): Boolean =
    stationM != null && placeM != null && abs(stationM - placeM) > limitM

private fun String.toInstantMillis(): Long? =
    runCatching { OffsetDateTime.parse(this).toInstant().toEpochMilli() }.getOrNull()
