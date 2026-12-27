package com.example.weather.data.repository

import com.example.weather.data.api.AirQualityClient
import com.example.weather.data.api.JmaAmedasClient
import com.example.weather.data.api.OpenMeteoClient
import com.example.weather.data.api.RainRadars
import com.example.weather.data.model.TemperatureAccuracyState
import com.example.weather.data.model.WeatherLocation
import com.example.weather.data.model.WeatherSnapshot
import com.example.weather.data.model.applyConsumerForecastProjection
import com.example.weather.data.model.enforcePrecipitationConsistency
import com.example.weather.data.model.isInJapan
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
) {
    /** A fresh forecast without changing the selected place, forecast cache or widgets. */
    suspend fun fetchBasic(location: WeatherLocation): WeatherSnapshot =
        openMeteoClient.fetchForecast(location).enforcePrecipitationConsistency()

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
                null
            }
        }
        val airQuality = async {
            runCatching { airQualityClient.fetchAirQuality(location) }.getOrNull()
        }
        val radar = async { rainRadars.at(location)?.latestReading(location) }
        val accuracy = async { accuracyState() }
        val consensus = temperatureConsensusEngine.apply(
            base = forecast.await(),
            modelForecast = temperatureModels.await(),
            observation = observation.await(),
            previousAccuracyState = accuracy.await(),
        )
        val snapshot = consensus.snapshot.copy(
            airQuality = airQuality.await(),
            radarPrecipitation = radar.await()?.precipitation,
            radarNowcast = radar.await()?.nowcast,
        )
        consensus.copy(snapshot = snapshot.enforcePrecipitationConsistency().applyConsumerForecastProjection())
    }
}
