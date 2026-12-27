package com.example.weather.data.api

import com.example.weather.data.model.DwdRadarReading
import com.example.weather.data.model.RadarObservation
import com.example.weather.data.model.WeatherLocation
import com.example.weather.data.model.isCoveredByDwdRadar
import com.example.weather.data.model.parseDwdRadar
import java.io.IOException
import java.time.Instant
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request

private val BrightSkyTime = DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm'Z'").withZone(ZoneOffset.UTC)

/** DWD radar (observation and nowcast) from the free, key-less Bright Sky API. */
class DwdRadarClient(
    private val httpClient: OkHttpClient,
    private val json: Json,
) : RainRadar {
    private val radarClient by lazy {
        httpClient.newBuilder().callTimeout(8, TimeUnit.SECONDS).build()
    }

    override fun covers(location: WeatherLocation): Boolean = location.isCoveredByDwdRadar()

    override suspend fun latestReading(location: WeatherLocation): RadarReading {
        val reading = runCatching { latest(location) }.getOrNull()
        return RadarReading(reading?.precipitation, reading?.nowcast)
    }

    internal suspend fun latest(location: WeatherLocation): DwdRadarReading? {
        if (!location.isCoveredByDwdRadar()) return null
        return withContext(Dispatchers.IO) {
            val now = System.currentTimeMillis()
            val url = "https://api.brightsky.dev/radar".toHttpUrl().newBuilder()
                .addQueryParameter("lat", location.latitude.toString())
                .addQueryParameter("lon", location.longitude.toString())
                .addQueryParameter("distance", "1000")
                .addQueryParameter("format", "plain")
                .addQueryParameter("date", BrightSkyTime.format(Instant.ofEpochMilli(now - 20 * 60_000L)))
                .addQueryParameter("last_date", BrightSkyTime.format(Instant.ofEpochMilli(now + 75 * 60_000L)))
                .build()
            // Accept-Encoding is left to OkHttp, which requests and unpacks the gzip the API requires.
            val request = Request.Builder()
                .url(url)
                .header("User-Agent", "PersonalWeather/1.0")
                .build()
            radarClient.newCall(request).execute().use { response ->
                if (!response.isSuccessful) throw IOException("Bright Sky radar request failed: HTTP ${response.code}")
                val body = response.body?.string() ?: throw IOException("Bright Sky radar response was empty")
                parseDwdRadar(json, body, System.currentTimeMillis())
            }
        }
    }

    override suspend fun latestObservation(location: WeatherLocation): RadarObservation? =
        latest(location)?.toObservation()
}
