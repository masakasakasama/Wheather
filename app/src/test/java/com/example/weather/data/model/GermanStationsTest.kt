package com.example.weather.data.model

import java.time.Instant
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class GermanStationsTest {
    private val now = Instant.parse("2026-12-28T20:40:00Z").toEpochMilli()

    private fun station(
        wmo: String?,
        distance: Double,
        height: Double = 110.0,
        lastRecord: String? = "2027-01-07T22:00:00+00:00",
        type: String = "forecast",
    ) = BrightSkySource(
        id = distance.toInt(),
        wmoStationId = wmo,
        observationType = type,
        height = height,
        lastRecord = lastRecord,
        distance = distance,
    )

    @Test
    fun germanyIsDecidedByCountryCodeThenByCoordinates() {
        assertTrue(WeatherLocation("x", 0.0, 0.0, "DE").isInGermanForecastArea())
        assertFalse(WeatherLocation("Strasbourg", 48.58, 7.75, "FR").isInGermanForecastArea())
        assertTrue(WeatherLocation("現在地", 49.4, 8.67).isInGermanForecastArea())
        assertFalse(WeatherLocation("現在地", 35.68, 139.76).isInGermanForecastArea())
        assertFalse(WeatherLocation("現在地", 46.9, 7.4).isInGermanForecastArea())
    }

    @Test
    fun takesTheThreeNearestLiveForecastStationsNearThePlacesHeight() {
        val sources = BrightSkySources(
            listOf(
                station("STALE", 100.0, lastRecord = "2026-06-20T10:00:00+00:00"),
                station("NOEND", 200.0, lastRecord = null),
                station("HIGH", 300.0, height = 300.0),
                station("SYNOP", 400.0, type = "synop"),
                station("bad/id", 450.0),
                station(null, 460.0),
                station("FAR", 9000.0),
                station("B", 2000.0),
                station("A", 1000.0),
                station("A", 1100.0),
                station("C", 3000.0),
            ),
        )

        val chosen = selectForecastStations(sources, elevationM = 110.0, nowMillis = now)

        assertEquals(listOf("A", "B", "C"), chosen.map { it.id })
        assertEquals(1.0 / 3.0, chosen.first().weight, 1e-9)
        assertEquals("HIGH", selectForecastStations(sources, elevationM = null, nowMillis = now).first().id)
    }

    @Test
    fun fewerThanThreeStationsAreEnough() {
        val sources = BrightSkySources(listOf(station("A", 1000.0)))

        assertEquals(1, selectForecastStations(sources, 110.0, now).size)
        assertTrue(selectForecastStations(BrightSkySources(), 110.0, now).isEmpty())
    }

    private fun response(
        distance: Double = 9000.0,
        height: Double = 97.9,
        timestamp: String = "2026-12-28T20:30:00+00:00",
        fallback: Map<String, Int> = mapOf("temperature" to 2),
    ) = BrightSkyCurrentWeather(
        weather = BrightSkyReading(sourceId = 1, timestamp = timestamp, temperature = 8.6, fallbackSourceIds = fallback),
        sources = listOf(
            BrightSkySource(id = 1, dwdStationId = "15514", height = 105.5, stationName = "Heidelberg", distance = 500.0),
            BrightSkySource(id = 2, dwdStationId = "05906", height = height, stationName = "Mannheim", distance = distance),
        ),
    )

    @Test
    fun theTemperatureComesFromTheFallbackSourceAndIsMovedToThePlacesHeight() {
        val observation = selectGermanObservation(response(), elevationM = 147.9, nowMillis = now)!!

        assertEquals("dwd:05906", observation.stationId)
        assertEquals("Mannheim", observation.stationName)
        assertEquals(9.0, observation.distanceKm)
        assertEquals(8.6, observation.measuredC)
        assertEquals(8.275, observation.temperatureC, 1e-9)
        assertEquals("ドイツ気象局", observation.provider)
        assertEquals("Heidelberg", selectGermanObservation(response(fallback = emptyMap()), 110.0, now)?.stationName)
    }

    @Test
    fun aMeasurementTooFarTooOldOrAtAnotherHeightIsNotUsed() {
        assertNull(selectGermanObservation(response(distance = 15_100.0), 100.0, now))
        assertNull(selectGermanObservation(response(height = 210.0), 100.0, now))
        assertNull(selectGermanObservation(response(timestamp = "2026-12-28T19:45:00+00:00"), 100.0, now))
        assertEquals(8.6, selectGermanObservation(response(height = 210.0), null, now)?.temperatureC)
    }

    @Test
    fun dwdReportsStayFreshLongerThanAmedas() {
        val dwd = CurrentTemperatureSource(
            kind = CurrentTemperatureKind.OBSERVATION,
            provider = "ドイツ気象局",
            dataTimeMillis = now - 40 * 60_000L,
        )

        assertTrue(dwd.hasFreshObservation(now))
        assertFalse(dwd.hasFreshObservation(now + 11 * 60_000L))
        assertFalse(dwd.copy(provider = "気象庁アメダス").hasFreshObservation(now))
    }
}
