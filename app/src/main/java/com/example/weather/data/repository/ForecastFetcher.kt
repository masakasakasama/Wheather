package com.example.weather.data.repository

import com.example.weather.data.api.AirQualityClient
import com.example.weather.data.api.DwdStationClient
import com.example.weather.data.api.JmaAmedasClient
import com.example.weather.data.api.OpenMeteoClient
import com.example.weather.data.api.RainRadars
import com.example.weather.data.model.GERMAN_RAIN_SOURCE
import com.example.weather.data.model.GermanStationForecast
import com.example.weather.data.model.TemperatureAccuracyState
import com.example.weather.data.model.WeatherLocation
import com.example.weather.data.model.WeatherSnapshot
import com.example.weather.data.model.applyConsumerForecastProjection
import com.example.weather.data.model.coversRain
import com.example.weather.data.model.enforcePrecipitationConsistency
import com.example.weather.data.model.isInJapan
import com.example.weather.data.model.mergeGermanRain
import com.example.weather.data.model.zoneOrTokyo
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope

/** Gathers everything a forecast is made of. Only the Open-Meteo forecast is essential. */
internal class ForecastFetcher(
    private val openMeteoClient: OpenMeteoClient,
    private val airQualityClient: AirQualityClient,
    private val amedasClient: JmaAmedasClient,
    private val rainRadars: RainRadars,
    private val temperatureConsensusEngine: TemperatureConsensusEngine,
    private val accuracyState: suspend () -> TemperatureAccuracyState,
    private val dwdStations: DwdStationClient? = null,
) {
    /** A fresh forecast without changing the selected place, forecast cache or widgets. */
    suspend fun fetchBasic(location: WeatherLocation): WeatherSnapshot = coroutineScope {
        val forecast = async { openMeteoClient.fetchForecast(location) }
        val stations = dwdStations?.stationForecast(location) { forecast.await().locationElevationM }
        forecast.await().withGermanRain(stations).enforcePrecipitationConsistency()
    }

    suspend fun fetch(location: WeatherLocation): TemperatureConsensusResult = coroutineScope {
        val useJmaServices = location.isInJapan()
        val forecast = async { openMeteoClient.fetchForecast(location) }
        val temperatureModels = async {
            runCatching { openMeteoClient.fetchTemperatureModels(location) }.getOrNull()
        }
        val observation = async {
            if (useJmaServices) {
                runCatching {
                    amedasClient.latestTemperature(location) { forecast.await().locationElevationM }
                }.getOrNull()
            } else {
                dwdStations?.latestTemperature(location) { forecast.await().locationElevationM }
            }
        }
        val stations = async {
            dwdStations?.stationForecast(location) { forecast.await().locationElevationM }
        }
        val airQuality = async {
            runCatching { airQualityClient.fetchAirQuality(location) }.getOrNull()
        }
        val radar = async { rainRadars.at(location)?.latestReading(location) }
        val accuracy = async { accuracyState() }
        val base = forecast.await()
        val german = stations.await()
        val consensus = temperatureConsensusEngine.apply(
            base = base,
            modelForecast = temperatureModels.await(),
            observation = observation.await(),
            previousAccuracyState = accuracy.await(),
            german = german?.temperature(base),
            weatherSource = GERMAN_RAIN_SOURCE.takeIf { german?.coversRain(base) == true },
        )
        val snapshot = consensus.snapshot.withGermanRain(german).copy(
            airQuality = airQuality.await(),
            radarPrecipitation = radar.await()?.precipitation,
            radarNowcast = radar.await()?.nowcast,
        )
        consensus.copy(snapshot = snapshot.enforcePrecipitationConsistency().applyConsumerForecastProjection())
    }

    private fun GermanStationForecast.temperature(base: WeatherSnapshot): GermanTemperature = GermanTemperature(
        series = temperatureSeries(base.hourly.map { it.time }, zoneOrTokyo(base.timezone)),
        stationCount = stationCount,
    )

    private fun WeatherSnapshot.withGermanRain(stations: GermanStationForecast?): WeatherSnapshot =
        stations?.let { mergeGermanRain(it) } ?: this
}
