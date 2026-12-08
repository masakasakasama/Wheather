package com.example.weather.data.api

import com.example.weather.data.model.AmedasObservationValue
import com.example.weather.data.model.AmedasStation
import com.example.weather.data.model.WeatherLocation
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class JmaAmedasClientTest {
    private val client = JmaAmedasClient(noNetworkHttpClient(), Json { ignoreUnknownKeys = true })

    @Test
    fun selectsNearestNormalQualityTemperatureStation() {
        val stations = mapOf(
            "near" to station("近い観測所", 35, 41.0, 139, 46.0),
            "far" to station("遠い観測所", 35, 50.0, 139, 55.0),
        )
        val observations = mapOf(
            "near" to AmedasObservationValue(temp = listOf(31.8, 0.0)),
            "far" to AmedasObservationValue(temp = listOf(29.0, 0.0)),
        )

        val result = client.selectNearestTemperature(
            WeatherLocation("現在地", 35.6812, 139.7671),
            stations,
            observations,
            observedAtMillis = 123L,
        )

        assertEquals("near", result?.stationId)
        assertEquals(31.8, result?.temperatureC)
        assertEquals(123L, result?.observedAtMillis)
    }

    @Test
    fun rejectsQuestionableQualityAndDistantStations() {
        val stations = mapOf(
            "bad" to station("品質不良", 35, 41.0, 139, 46.0),
            "distant" to station("遠すぎる", 36, 30.0, 140, 40.0),
        )
        val observations = mapOf(
            "bad" to AmedasObservationValue(temp = listOf(31.8, 1.0)),
            "distant" to AmedasObservationValue(temp = listOf(30.0, 0.0)),
        )

        val result = client.selectNearestTemperature(
            WeatherLocation("現在地", 35.6812, 139.7671),
            stations,
            observations,
            observedAtMillis = 123L,
        )

        assertNull(result)
    }

    @Test
    fun rejectsStationsBeyondTenKilometres() {
        // ~13 km north-east of Tokyo Station: used to be accepted with the old 30 km limit.
        val stations = mapOf("edge" to station("13km先", 35, 47.0, 139, 50.0))
        val observations = mapOf("edge" to AmedasObservationValue(temp = listOf(20.0, 0.0)))

        val result = client.selectNearestTemperature(
            WeatherLocation("東京駅", 35.6812, 139.7671),
            stations,
            observations,
            observedAtMillis = 1L,
        )

        assertNull(result)
    }

    @Test
    fun skipsNearbyStationWithLargeElevationDifference() {
        val stations = mapOf(
            "hill" to station("山の上", 35, 41.0, 139, 46.0, alt = 420.0),
            "flat" to station("平地", 35, 42.5, 139, 47.5, alt = 30.0),
        )
        val observations = mapOf(
            "hill" to AmedasObservationValue(temp = listOf(17.0, 0.0)),
            "flat" to AmedasObservationValue(temp = listOf(20.0, 0.0)),
        )

        val result = client.selectNearestTemperature(
            WeatherLocation("現在地", 35.6812, 139.7671),
            stations,
            observations,
            observedAtMillis = 1L,
            locationElevationM = 20.0,
        )

        assertEquals("flat", result?.stationId)
    }

    @Test
    fun unknownElevationFallsBackToDistanceOnly() {
        val stations = mapOf("hill" to station("山の上", 35, 41.0, 139, 46.0, alt = 420.0))
        val observations = mapOf("hill" to AmedasObservationValue(temp = listOf(17.0, 0.0)))

        val result = client.selectNearestTemperature(
            WeatherLocation("現在地", 35.6812, 139.7671),
            stations,
            observations,
            observedAtMillis = 1L,
            locationElevationM = null,
        )

        assertEquals("hill", result?.stationId)
    }

    @Test
    fun overseasLocationDoesNotRequestJmaObservations() = runBlocking {
        val result = client.latestTemperature(
            WeatherLocation("釜山", 35.1796, 129.0756, countryCode = "KR"),
        )

        assertNull(result)
    }

    private fun station(
        name: String,
        latDegree: Int,
        latMinute: Double,
        lonDegree: Int,
        lonMinute: Double,
        alt: Double? = null,
    ) = AmedasStation(
        lat = listOf(latDegree.toDouble(), latMinute),
        lon = listOf(lonDegree.toDouble(), lonMinute),
        alt = alt,
        name = name,
    )

    private fun noNetworkHttpClient(): OkHttpClient = OkHttpClient.Builder()
        .addInterceptor { throw AssertionError("Overseas location must not call JMA AMeDAS") }
        .build()
}
