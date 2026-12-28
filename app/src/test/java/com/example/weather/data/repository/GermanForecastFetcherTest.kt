package com.example.weather.data.repository

import com.example.weather.data.api.AirQualityClient
import com.example.weather.data.api.DwdStationClient
import com.example.weather.data.api.JmaAmedasClient
import com.example.weather.data.api.OpenMeteoClient
import com.example.weather.data.api.RainRadars
import com.example.weather.data.model.CurrentTemperatureKind
import com.example.weather.data.model.TemperatureAccuracyState
import com.example.weather.data.model.WeatherLocation
import com.example.weather.data.model.WeatherSnapshot
import com.example.weather.data.model.mosmixKmz
import java.time.Instant
import java.time.ZoneId
import java.time.temporal.ChronoUnit
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody

class GermanForecastFetcherTest {
    private val zone = ZoneId.of("Europe/Berlin")
    private val hourStart = Instant.now().atZone(zone).truncatedTo(ChronoUnit.HOURS)
    private val heidelberg = WeatherLocation("Heidelberg", 49.4, 8.67, "DE")

    private val times = (0..5).map { hourStart.plusHours(it.toLong()) }

    private val openMeteo: String
        get() {
            val labels = times.joinToString(",") { "\"${it.toLocalDateTime()}\"" }
            fun list(value: String) = times.joinToString(",") { value }
            return """{"timezone":"Europe/Berlin","elevation":110,
                "current":{"time":"${hourStart.toLocalDateTime()}","temperature_2m":5,"weather_code":3,"precipitation":0},
                "hourly":{"time":[$labels],"temperature_2m":[${list("5")}],"precipitation_probability":[${list("10")}],
                "weather_code":[${list("3")}],"precipitation":[${list("0")}]},
                "daily":{"time":[]}}"""
        }

    private val sources = """{"sources":[{"id":1,"wmo_station_id":"K2693","observation_type":"forecast",
        "height":110,"distance":3000,"last_record":"${Instant.now().plusSeconds(10 * 86_400)}"}]}"""

    private val weather
        get() = """{"weather":{"source_id":2,"timestamp":"${Instant.now().minusSeconds(600)}","temperature":8.0},
            "sources":[{"id":2,"dwd_station_id":"05906","height":110,"station_name":"Mannheim","distance":9000}]}"""

    private val kmz
        get() = mosmixKmz(
            Instant.now().minusSeconds(3600).toEpochMilli(),
            (0..6).map { hourStart.plusHours(it.toLong()).toInstant().toEpochMilli() },
            mapOf("TTT" to "280.15 ".repeat(7), "R101" to "90 ".repeat(7), "RR1c" to "0.4 ".repeat(7)),
        )

    /** @param failing hosts and paths that answer 500. */
    private fun fetch(
        location: WeatherLocation,
        failing: List<String> = emptyList(),
        requested: MutableList<String> = mutableListOf(),
        basic: Boolean = false,
    ): WeatherSnapshot = runBlocking {
        val json = Json { ignoreUnknownKeys = true }
        val http = OkHttpClient.Builder().addInterceptor { chain ->
            val url = chain.request().url.toString()
            synchronized(requested) { requested += url }
            val body = when {
                failing.any { it in url } -> null
                "api.open-meteo.com" in url && "models=" !in url -> openMeteo.toByteArray()
                "/sources" in url -> sources.toByteArray()
                "/current_weather" in url -> weather.toByteArray()
                "opendata.dwd.de" in url -> kmz
                else -> null
            }
            Response.Builder()
                .request(chain.request())
                .protocol(Protocol.HTTP_1_1)
                .code(if (body == null) 500 else 200)
                .message("test")
                .body((body ?: ByteArray(0)).toResponseBody("application/octet-stream".toMediaType()))
                .build()
        }.build()
        val fetcher = ForecastFetcher(
            openMeteoClient = OpenMeteoClient(http, json),
            airQualityClient = AirQualityClient(http, json),
            amedasClient = JmaAmedasClient(http, json),
            rainRadars = RainRadars(emptyList()),
            temperatureConsensusEngine = TemperatureConsensusEngine(),
            accuracyState = { TemperatureAccuracyState() },
            dwdStations = DwdStationClient(http, json),
        )
        if (basic) fetcher.fetchBasic(location) else fetcher.fetch(location).snapshot
    }

    @Test
    fun aGermanPlaceUsesStationForecastAndMeasurement() {
        val snapshot = fetch(heidelberg)

        assertEquals(8.0, snapshot.current.temperatureC)
        assertEquals("Mannheim", snapshot.currentTemperatureSource.stationName)
        assertEquals(90, snapshot.hourly.first().precipitationProbability)
        assertEquals(
            "気温: ドイツ気象局 地点予報（MOSMIX 1地点）・実測補正 / 雨: ドイツ気象局 地点予報 + Open-Meteo",
            snapshot.forecastSource,
        )
    }

    @Test
    fun theUmbrellaForecastCarriesTheMergedRain() {
        val requested = mutableListOf<String>()
        val snapshot = fetch(heidelberg, requested = requested, basic = true)

        assertEquals(90, snapshot.hourly.first().precipitationProbability)
        assertEquals(61, snapshot.hourly.first().weatherCode)
        assertTrue(requested.none { "/current_weather" in it })
    }

    @Test
    fun eachFailedPartFallsBackOnItsOwn() {
        listOf("/sources", "opendata.dwd.de").forEach { failing ->
            val snapshot = fetch(heidelberg, failing = listOf(failing))

            assertEquals(10, snapshot.hourly.first().precipitationProbability)
            assertEquals("Open-Meteo Best Match", snapshot.forecastSource)
            assertEquals(8.0, snapshot.current.temperatureC)
        }
        val unmeasured = fetch(heidelberg, failing = listOf("/current_weather"))

        assertEquals(CurrentTemperatureKind.MODEL_ESTIMATE, unmeasured.currentTemperatureSource.kind)
        assertEquals(90, unmeasured.hourly.first().precipitationProbability)
        assertTrue("実測補正" !in unmeasured.forecastSource)
    }

    @Test
    fun otherCountriesNeverAskDwd() {
        val requested = mutableListOf<String>()
        fetch(WeatherLocation("Paris", 48.85, 2.35, "FR"), requested = requested)
        fetch(WeatherLocation("東京", 35.68, 139.76, "JP"), requested = requested, basic = true)

        assertTrue(requested.none { "brightsky" in it || "opendata.dwd.de" in it })
    }
}
