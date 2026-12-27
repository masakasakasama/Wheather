package com.example.weather.data.api

import com.example.weather.data.model.WeatherLocation
import com.example.weather.data.model.isInJapan
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import okhttp3.OkHttpClient
import java.util.concurrent.TimeUnit

private const val OfficeCacheTime = 15 * 60_000L
private const val AreaCacheTime = 24 * 60 * 60_000L

/** Reads the separate, attributed public forecast; it never writes into the point-model forecast. */
internal class JmaRegionalForecastClient(
    private val json: Json,
    private val get: suspend (String) -> String?,
    private val clock: () -> Long = System::currentTimeMillis,
) {
    constructor(httpClient: OkHttpClient, json: Json) : this(json, boundedRead(httpClient))

    private data class Cached<T>(val time: Long, val value: T) {
        fun current(now: Long, maxAge: Long) = value.takeIf { now - time in 0..maxAge }
    }

    private val areaMutex = Mutex()
    private val forecastMutex = Mutex()
    private var areaIndex: Cached<JmaAreaIndex>? = null
    private val officeForecasts = mutableMapOf<String, Cached<JsonArray>>()

    suspend fun fetch(location: WeatherLocation): JmaRegionalReading? {
        if (!location.isInJapan()) return null
        return try {
            withContext(Dispatchers.Default) {
                val area = areas()?.resolve(location) ?: return@withContext null
                val forecast = forecastMutex.withLock {
                    officeDocuments(area.officeCode)?.let { parseJmaForecast(it, area.areaCode, clock()) }
                }
                forecast?.let { JmaRegionalReading(location, it) }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            null
        }
    }

    /** Call while holding [forecastMutex]. */
    private suspend fun officeDocuments(officeCode: String): JsonArray? =
        officeForecasts[officeCode]?.current(clock(), OfficeCacheTime)
            ?: (get("$JMA_BOSAI_URL/forecast/data/forecast/$officeCode.json")
                ?.let(json::parseToJsonElement) as? JsonArray)
                ?.also { officeForecasts[officeCode] = Cached(clock(), it) }

    private suspend fun areas(): JmaAreaIndex? = areaMutex.withLock {
        areaIndex?.current(clock(), AreaCacheTime) ?: coroutineScope {
            val geometry = async { get("$JMA_BOSAI_URL/common/const/geojson/class10s.json") }
            val offices = async { get("$JMA_BOSAI_URL/forecast/const/forecast_area.json") }
            val features = geometry.await()?.let(json::parseToJsonElement) as? JsonObject
            val crosswalk = offices.await()?.let(json::parseToJsonElement) as? JsonObject
            if (features == null || crosswalk == null) null else JmaAreaIndex.build(features, crosswalk)
                ?.also { areaIndex = Cached(clock(), it) }
        }
    }
}

private fun boundedRead(httpClient: OkHttpClient): suspend (String) -> String? {
    val client = httpClient.newBuilder().callTimeout(8, TimeUnit.SECONDS).build()
    return { url ->
        withContext(Dispatchers.IO) {
            client.newCall(getRequest(url)).execute().use { response ->
                val max = 1_500_000L
                if (!response.isSuccessful) null else response.peekBody(max + 1).bytes()
                    .takeIf { it.size <= max }?.toString(Charsets.UTF_8)
            }
        }
    }
}
