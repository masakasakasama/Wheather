package com.example.weather.data.api

import com.example.weather.data.model.BrightSkyCurrentWeather
import com.example.weather.data.model.BrightSkySources
import com.example.weather.data.model.GermanStation
import com.example.weather.data.model.GermanStationForecast
import com.example.weather.data.model.MosmixForecast
import com.example.weather.data.model.StationMosmix
import com.example.weather.data.model.TemperatureObservation
import com.example.weather.data.model.WeatherLocation
import com.example.weather.data.model.isInGermanForecastArea
import com.example.weather.data.model.parseMosmixKmz
import com.example.weather.data.model.selectForecastStations
import com.example.weather.data.model.selectGermanObservation
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient

private const val BRIGHT_SKY_URL = "https://api.brightsky.dev"
private const val MOSMIX_URL =
    "https://opendata.dwd.de/weather/local_forecasts/mos/MOSMIX_L/single_stations"
private const val SOURCE_DISTANCE_M = 30_000
private const val MOSMIX_KEEP_MILLIS = 30 * 60 * 1000L

/**
 * DWD station forecasts (MOSMIX) and measurements. Both are extras for German places:
 * any failure gives null, and the app keeps to Open-Meteo.
 */
internal class DwdStationClient(
    private val httpClient: OkHttpClient,
    private val json: Json,
    private val nowMillis: () -> Long = System::currentTimeMillis,
) {
    private val shortClient by lazy {
        httpClient.newBuilder().callTimeout(8, TimeUnit.SECONDS).build()
    }
    private val mosmixCache = ConcurrentHashMap<String, Pair<Long, MosmixForecast>>()

    /** @param elevationM awaited only after the station list is on its way. */
    suspend fun stationForecast(
        location: WeatherLocation,
        elevationM: suspend () -> Double?,
    ): GermanStationForecast? {
        if (!location.isInGermanForecastArea()) return null
        return coroutineScope {
            val sources = async(Dispatchers.IO) { runCatching { sources(location) }.getOrNull() }
            val elevation = elevationM()
            val chosen = sources.await()?.let { selectForecastStations(it, elevation, nowMillis()) }.orEmpty()
            val loaded = chosen
                .map { station -> async(Dispatchers.IO) { load(station) } }
                .awaitAll()
                .filterNotNull()
            if (loaded.isEmpty()) null else GermanStationForecast(loaded, elevation)
        }
    }

    suspend fun latestTemperature(
        location: WeatherLocation,
        elevationM: suspend () -> Double?,
    ): TemperatureObservation? {
        if (!location.isInGermanForecastArea()) return null
        val response = withContext(Dispatchers.IO) {
            runCatching {
                val url = "$BRIGHT_SKY_URL/current_weather".toHttpUrl().newBuilder()
                    .addQueryParameter("lat", location.latitude.toString())
                    .addQueryParameter("lon", location.longitude.toString())
                    .build()
                    .toString()
                json.decodeFromString<BrightSkyCurrentWeather>(shortClient.getText(url, "Bright Sky weather"))
            }.getOrNull()
        } ?: return null
        return selectGermanObservation(response, elevationM(), nowMillis())
    }

    private fun sources(location: WeatherLocation): BrightSkySources {
        val url = "$BRIGHT_SKY_URL/sources".toHttpUrl().newBuilder()
            .addQueryParameter("lat", location.latitude.toString())
            .addQueryParameter("lon", location.longitude.toString())
            .addQueryParameter("max_dist", SOURCE_DISTANCE_M.toString())
            .build()
            .toString()
        return json.decodeFromString(shortClient.getText(url, "Bright Sky sources"))
    }

    private fun load(station: GermanStation): StationMosmix? {
        val now = nowMillis()
        val cached = mosmixCache[station.id]?.takeIf { now - it.first < MOSMIX_KEEP_MILLIS }?.second
        val forecast = cached ?: runCatching {
            val url = "$MOSMIX_URL/${station.id}/kml/MOSMIX_L_LATEST_${station.id}.kmz"
            parseMosmixKmz(shortClient.getBytes(url, "DWD MOSMIX"))
        }.getOrNull()?.also { mosmixCache[station.id] = now to it }
        return forecast?.takeIf { it.isRecent(now) }?.let { StationMosmix(station, it) }
    }
}
