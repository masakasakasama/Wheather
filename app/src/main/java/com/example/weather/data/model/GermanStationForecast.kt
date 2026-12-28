package com.example.weather.data.model

import java.time.ZoneId
import kotlin.math.roundToInt

internal const val DWD_MOSMIX_MODEL_ID = "dwd_mosmix"
private const val DWD_MOSMIX_NAME = "ドイツ気象局 地点予報"

/** Temperature change per metre of height. */
internal const val LAPSE_RATE_C_PER_M = 0.0065

/** A DWD station for which MOSMIX is computed. */
internal data class GermanStation(val id: String, val heightM: Double?, val distanceKm: Double) {
    val weight: Double get() = 1.0 / (distanceKm + 2.0)
}

internal data class StationMosmix(val station: GermanStation, val forecast: MosmixForecast)

/** The stations' rain values for one hour. */
internal data class StationRain(
    val probabilityPercent: Int,
    val amountMm: Double?,
    val weatherCode: Int?,
    val cloudPercent: Double?,
)

/** The nearby stations' forecasts, combined for one place: nearer stations weigh more. */
internal class GermanStationForecast(
    stations: List<StationMosmix>,
    private val elevationM: Double?,
) {
    private val stations = stations.sortedBy { it.station.distanceKm }

    val stationCount: Int get() = stations.size

    /** At [timeMillis], moved to the place's height. */
    fun temperatureC(timeMillis: Long): Double? = weighted(timeMillis) { station, step ->
        val temperature = step.temperatureC ?: return@weighted null
        val height = station.heightM
        if (height == null || elevationM == null) {
            temperature
        } else {
            temperature + LAPSE_RATE_C_PER_M * (height - elevationM)
        }
    }

    /** For the hour that ends at [endMillis]; null when no station gives a chance of rain. */
    fun rain(endMillis: Long): StationRain? {
        val probability = weighted(endMillis) { _, step -> step.rainChancePercent } ?: return null
        return StationRain(
            probabilityPercent = probability.roundToInt().coerceIn(0, 100),
            amountMm = weighted(endMillis) { _, step -> step.rainMm },
            weatherCode = stations.firstNotNullOfOrNull { it.forecast.steps[endMillis]?.weatherCode },
            cloudPercent = weighted(endMillis) { _, step -> step.cloudPercent },
        )
    }

    /** MOSMIX as one more temperature model, at the given local hour times. */
    fun temperatureSeries(times: List<String>, zone: ZoneId): ModelTemperatureSeries = ModelTemperatureSeries(
        modelId = DWD_MOSMIX_MODEL_ID,
        displayName = DWD_MOSMIX_NAME,
        points = times.map { time ->
            val millis = parseForecastTime(time)?.atZone(zone)?.toInstant()?.toEpochMilli()
            ModelTemperaturePoint(time, millis?.let(::temperatureC))
        },
    )

    private fun weighted(timeMillis: Long, value: (GermanStation, MosmixStep) -> Double?): Double? {
        var sum = 0.0
        var weights = 0.0
        stations.forEach { (station, forecast) ->
            val v = forecast.steps[timeMillis]?.let { value(station, it) } ?: return@forEach
            sum += v * station.weight
            weights += station.weight
        }
        return if (weights > 0.0) sum / weights else null
    }
}
