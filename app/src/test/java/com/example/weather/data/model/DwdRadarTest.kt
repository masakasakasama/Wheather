package com.example.weather.data.model

import com.example.weather.data.api.DwdRadarClient
import java.time.Instant
import java.time.OffsetDateTime
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.OkHttpClient

class DwdRadarTest {
    private val json = Json { ignoreUnknownKeys = true }
    private val fixture = javaClass.classLoader!!.getResource("dwd_radar_heidelberg.json")!!.readText()

    @Test
    fun dryNowWithDryNowcast() {
        val now = at("2026-12-27T12:32:00Z")
        val reading = parseDwdRadar(json, fixture, now)!!

        assertEquals(at("2026-12-27T12:30:00Z"), reading.precipitation.observedAtMillis)
        assertEquals(0.0, reading.precipitation.intensityLowerBoundMmPerHour)
        assertEquals(at("2026-12-27T12:30:00Z"), reading.nowcast!!.baseTimeMillis)
        assertEquals(12, reading.nowcast!!.steps.size)
        val outlook = reading.nowcast!!.outlook(now)!!
        assertNull(outlook.firstRain)
        assertEquals(at("2026-12-27T13:30:00Z"), outlook.coveredUntilMillis)
        assertFalse(reading.nearbyEcho)
        assertEquals(RadarEcho.NOT_DETECTED, reading.toObservation().echo)
    }

    @Test
    fun rainUsesTheMeanOfTheLastTwoMedians() {
        val reading = parseDwdRadar(json, recordsUntil("2026-12-27T11:40:00Z"), at("2026-12-27T11:42:00Z"))!!

        // Medians: 34 at 11:35 and 18 at 11:40.
        assertEquals((34 + 18) / 2.0 * 0.12, reading.precipitation.intensityLowerBoundMmPerHour, 1e-9)
        assertTrue(reading.toObservation().raining)
        assertEquals(RadarEcho.AT_POINT, reading.toObservation().echo)
    }

    @Test
    fun rainThatJustStoppedIsDry() {
        val reading = parseDwdRadar(json, recordsUntil("2026-12-27T11:50:00Z"), at("2026-12-27T11:52:00Z"))!!

        assertEquals(0.0, reading.precipitation.intensityLowerBoundMmPerHour)
        assertFalse(reading.toObservation().raining)
    }

    @Test
    fun aSingleFrameIsUnknownNotDry() {
        val only = records { it == Instant.parse("2026-12-27T12:30:00Z") }

        assertNull(parseDwdRadar(json, only, at("2026-12-27T12:32:00Z")))
    }

    @Test
    fun weakEchoThreshold() {
        val now = at("2026-12-27T12:07:00Z")

        val three = parseDwdRadar(json, uniform(3), now)!!
        assertEquals(0.0, three.precipitation.intensityLowerBoundMmPerHour)
        val four = parseDwdRadar(json, uniform(4), now)!!
        assertEquals(0.48, four.precipitation.intensityLowerBoundMmPerHour, 1e-9)
        assertTrue(four.toObservation().raining)
    }

    @Test
    fun coverage() {
        assertTrue(WeatherLocation("現在地", 49.40, 8.69).isCoveredByDwdRadar())
        assertTrue(WeatherLocation("Munich", 48.137, 11.575, "DE").isCoveredByDwdRadar())
        uncovered.forEach { assertFalse(it.isCoveredByDwdRadar(), it.name) }
    }

    @Test
    fun uncoveredPlacesNeverUseTheNetwork() = runBlocking {
        val client = DwdRadarClient(
            OkHttpClient.Builder()
                .addInterceptor { throw AssertionError("Uncovered location must not call Bright Sky") }
                .build(),
            json,
        )
        uncovered.forEach {
            assertNull(client.latest(it))
            assertNull(client.latestObservation(it))
        }
    }

    private val uncovered = listOf(
        WeatherLocation("Sydney", -33.87, 151.21, "AU"),
        WeatherLocation("Paris", 48.857, 2.352, "FR"),
        WeatherLocation("Vienna", 48.208, 16.373, "AT"),
        WeatherLocation("東京", 35.68, 139.69, "JP"),
    )

    private fun at(value: String) = Instant.parse(value).toEpochMilli()

    private fun recordsUntil(last: String) = records { !it.isAfter(Instant.parse(last)) }

    private fun records(keep: (Instant) -> Boolean): String {
        val root = json.parseToJsonElement(fixture).jsonObject
        val kept = root.getValue("radar").jsonArray.filter {
            keep(OffsetDateTime.parse(it.jsonObject.getValue("timestamp").jsonPrimitive.content).toInstant())
        }
        return JsonObject(root + ("radar" to JsonArray(kept))).toString()
    }

    private fun uniform(value: Int): String {
        val row = "[$value,$value,$value]"
        val frames = listOf("12:00", "12:05").joinToString(",") { time ->
            """{"timestamp":"2026-12-27T$time:00+00:00","source":"RADARCOMP::RV::2026-12-27T$time:00+00:00","precipitation_5":[$row,$row,$row]}"""
        }
        return """{"radar":[$frames]}"""
    }
}
