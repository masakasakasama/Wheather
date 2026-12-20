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
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import java.time.LocalDate
import java.time.OffsetDateTime
import java.time.ZoneId
import java.util.concurrent.TimeUnit
import kotlin.math.abs

private const val JMA = "https://www.jma.go.jp/bosai/"
private const val IssuedMaxAge = 13 * 60 * 60_000L // The regular overnight gap is 17:00 to 05:00.
private const val OfficeCacheTime = 15 * 60_000L
private const val AreaCacheTime = 24 * 60 * 60_000L
internal val JmaForecastZone: ZoneId = ZoneId.of("Asia/Tokyo")

data class JmaRegionalForecast(
    val areaCode: String,
    val areaName: String,
    val issuedAtMillis: Long,
    val weatherByDate: Map<LocalDate, String>,
) {
    fun isFresh(now: Long): Boolean = now - issuedAtMillis in 0..IssuedMaxAge

    val sourceUrl: String get() = "${JMA}forecast/#area_type=class10s&area_code=$areaCode"
}

data class JmaRegionalReading(val location: WeatherLocation, val forecast: JmaRegionalForecast)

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
                    val documents = officeForecasts[area.officeCode]?.current(clock(), OfficeCacheTime)
                        ?: (get("${JMA}forecast/data/forecast/${area.officeCode}.json")
                            ?.let(json::parseToJsonElement) as? JsonArray)
                            ?.also { officeForecasts[area.officeCode] = Cached(clock(), it) }
                    documents?.let { parseJmaForecast(it, area.areaCode, clock()) }
                }
                forecast?.let { JmaRegionalReading(location, it) }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            null
        }
    }

    private suspend fun areas(): JmaAreaIndex? = areaMutex.withLock {
        areaIndex?.current(clock(), AreaCacheTime) ?: coroutineScope {
            val geometry = async { get("${JMA}common/const/geojson/class10s.json") }
            val offices = async { get("${JMA}forecast/const/forecast_area.json") }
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
            client.newCall(Request.Builder().url(url).header("User-Agent", "PersonalWeather/1.0").build())
                .execute().use { response ->
                    val max = 1_500_000L
                    if (!response.isSuccessful) null else response.peekBody(max + 1).bytes()
                        .takeIf { it.size <= max }?.toString(Charsets.UTF_8)
                }
        }
    }
}

internal fun parseJmaForecast(documents: JsonArray, areaCode: String, now: Long): JmaRegionalForecast? =
    documents.mapNotNull { document ->
        val bulletin = document as? JsonObject ?: return@mapNotNull null
        val issued = bulletin.string("reportDatetime")?.let {
            runCatching { OffsetDateTime.parse(it).toInstant().toEpochMilli() }.getOrNull()
        } ?: return@mapNotNull null
        if (now - issued !in 0..IssuedMaxAge) return@mapNotNull null
        bulletin.array("timeSeries").orEmpty().firstNotNullOfOrNull { series ->
            val times = series.obj()?.array("timeDefines").orEmpty()
            val area = series.obj()?.array("areas")?.mapNotNull(JsonElement::obj)?.firstOrNull {
                it["area"]?.obj()?.string("code") == areaCode && !it.array("weathers").isNullOrEmpty()
            } ?: return@firstNotNullOfOrNull null
            val name = area["area"]?.obj()?.string("name")?.takeIf(String::isNotBlank) ?: return@firstNotNullOfOrNull null
            val daily = times.zip(area.array("weathers").orEmpty()).mapNotNull dayText@ { (time, weather) ->
                val date = time.text()?.let { text -> runCatching {
                    OffsetDateTime.parse(text).atZoneSameInstant(JmaForecastZone).toLocalDate()
                }.getOrNull() } ?: return@dayText null
                val text = weather.text()?.trim()?.takeIf(String::isNotEmpty) ?: return@dayText null
                date to text // The published wording, including uncertainty and qualifiers, is unchanged.
            }.toMap()
            if (daily.isEmpty()) null else JmaRegionalForecast(areaCode, name, issued, daily)
        }
    }.maxByOrNull { it.issuedAtMillis }

internal data class JmaAreaKey(val areaCode: String, val officeCode: String)
private data class Point(val lon: Double, val lat: Double)
private enum class Position { OUTSIDE, INSIDE, EDGE }

private class Ring(private val points: List<Point>) {
    private val left = points.minOf { it.lon }
    private val right = points.maxOf { it.lon }
    private val bottom = points.minOf { it.lat }
    private val top = points.maxOf { it.lat }

    fun relation(p: Point): Position {
        if (p.lon !in left..right || p.lat !in bottom..top) return Position.OUTSIDE
        var inside = false
        var a = points.last()
        for (b in points) {
            val dx = b.lon - a.lon
            val dy = b.lat - a.lat
            val cross = (p.lon - a.lon) * dy - (p.lat - a.lat) * dx
            if (abs(cross) <= 1e-10 && p.lon in minOf(a.lon, b.lon)..maxOf(a.lon, b.lon) &&
                p.lat in minOf(a.lat, b.lat)..maxOf(a.lat, b.lat)
            ) return Position.EDGE
            if ((a.lat > p.lat) != (b.lat > p.lat) && p.lon < a.lon + dx * (p.lat - a.lat) / dy) inside = !inside
            a = b
        }
        return if (inside) Position.INSIDE else Position.OUTSIDE
    }
}

private class Polygon(private val outer: Ring, private val holes: List<Ring>) {
    fun relation(p: Point): Position = when (val land = outer.relation(p)) {
        Position.OUTSIDE, Position.EDGE -> land
        Position.INSIDE -> when {
            holes.any { it.relation(p) == Position.EDGE } -> Position.EDGE
            holes.any { it.relation(p) == Position.INSIDE } -> Position.OUTSIDE
            else -> Position.INSIDE
        }
    }
}

internal class JmaAreaIndex private constructor(private val areas: List<Pair<JmaAreaKey, List<Polygon>>>) {
    fun resolve(location: WeatherLocation): JmaAreaKey? {
        val point = Point(location.longitude, location.latitude)
        val matches = mutableSetOf<JmaAreaKey>()
        for ((key, polygons) in areas) {
            for (polygon in polygons) {
                when (polygon.relation(point)) {
                    Position.EDGE -> return null  // Do not guess the side of a shared boundary.
                    Position.INSIDE -> matches.add(key)
                    Position.OUTSIDE -> Unit
                }
            }
        }
        return matches.singleOrNull()
    }

    companion object {
        fun build(features: JsonObject, offices: JsonObject): JmaAreaIndex? {
            val regionCode = Regex("[0-9]{6}")
            val mappings = offices.flatMap { (office, entries) ->
                if (!regionCode.matches(office)) emptyList() else (entries as? JsonArray).orEmpty().mapNotNull { entry ->
                    entry.obj()?.string("class10")?.takeIf(regionCode::matches)?.let { it to office }
                }
            }.groupBy({ it.first }, { it.second }).mapValues { (_, values) -> values.distinct().singleOrNull() }
            val shapes = features.array("features").orEmpty().mapNotNull { item ->
                val feature = item.obj() ?: return@mapNotNull null
                val code = feature["properties"]?.obj()?.string("code") ?: return@mapNotNull null
                val office = mappings[code] ?: return@mapNotNull null
                val geometry = feature["geometry"]?.obj() ?: return@mapNotNull null
                val coordinates = geometry.array("coordinates") ?: return@mapNotNull null
                val polygons = when (geometry.string("type")) {
                    "Polygon" -> listOf(coordinates)
                    "MultiPolygon" -> coordinates.mapNotNull { it as? JsonArray }
                    else -> emptyList()
                }.mapNotNull(::readPolygon)
                if (polygons.isEmpty()) null else JmaAreaKey(code, office) to polygons
            }
            return shapes.takeIf { it.isNotEmpty() }?.let(::JmaAreaIndex)
        }

        private fun readPolygon(raw: JsonArray): Polygon? {
            val rings = raw.map { reading ->
                val coordinates = reading as? JsonArray ?: return null
                val points = coordinates.map { coordinate ->
                    val pair = coordinate as? JsonArray ?: return null
                    val x = (pair.getOrNull(0) as? JsonPrimitive)?.doubleOrNull ?: return null
                    val y = (pair.getOrNull(1) as? JsonPrimitive)?.doubleOrNull ?: return null
                    if (x !in -180.0..180.0 || y !in -90.0..90.0) return null
                    Point(x, y)
                }
                if (points.size < 4 || points.first() != points.last()) return null
                Ring(points)
            }
            return rings.firstOrNull()?.let { Polygon(it, rings.drop(1)) }
        }
    }
}

private fun JsonElement.obj() = this as? JsonObject
private fun JsonElement.text() = (this as? JsonPrimitive)?.contentOrNull
private fun JsonObject.string(key: String) = get(key)?.text()
private fun JsonObject.array(key: String) = get(key) as? JsonArray
