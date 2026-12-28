package com.example.weather.data.model

import java.time.Instant
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFails
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class MosmixTest {
    private val issued = Instant.parse("2026-12-28T03:00:00Z").toEpochMilli()
    private val times = listOf(issued + 3_600_000L, issued + 7_200_000L)

    @Test
    fun readsKelvinMissingValuesAndNeededElements() {
        val forecast = parseMosmixKmz(
            mosmixKmz(
                issued,
                times,
                mapOf(
                    "TTT" to "279.85 -",
                    "RR1c" to "0.00 0.50",
                    "R101" to "15.00 61.00",
                    "ww" to "3.00 61.00",
                    "N" to "100.00 -",
                    "wwP" to "99.00 99.00",
                ),
            ),
        )

        assertEquals(issued, forecast.issuedAtMillis)
        val first = forecast.steps.getValue(times[0])
        assertEquals(6.7, first.temperatureC!!, 1e-9)
        assertEquals(15.0, first.rainChancePercent)
        assertEquals(3, first.weatherCode)
        val second = forecast.steps.getValue(times[1])
        assertNull(second.temperatureC)
        assertEquals(0.5, second.rainMm)
        assertNull(second.cloudPercent)
    }

    @Test
    fun aMissingElementLeavesItsValuesUnknown() {
        val forecast = parseMosmixKmz(mosmixKmz(issued, times, mapOf("TTT" to "279.85 280.00", "R101" to "1")))

        val step = forecast.steps.getValue(times[0])
        assertNull(step.rainMm)
        // A list shorter than the time steps cannot be matched to them.
        assertNull(step.rainChancePercent)
    }

    @Test
    fun brokenAndOversizedFilesAreRejected() {
        assertFails { parseMosmixKmz("not a zip".toByteArray()) }
        assertFails { parseMosmixKmz(zipped("a.kml", "<kml".toByteArray())) }
        assertFails { parseMosmixKmz(zipped("a.kml", "<kml/>".toByteArray())) }
        assertFails { parseMosmixKmz(zipped("a.kml", "<!DOCTYPE kml><kml/>".toByteArray())) }
        assertFails {
            parseMosmixKmz(mosmixKmz(issued, times, emptyMap(), padding = " ".repeat(4 * 1024 * 1024)))
        }
    }

    @Test
    fun aFileIssuedMoreThanEighteenHoursAgoIsTooOld() {
        val forecast = MosmixForecast(issued, emptyMap())

        assertTrue(forecast.isRecent(issued + 18 * 3_600_000L))
        assertFalse(forecast.isRecent(issued + 18 * 3_600_000L + 1))
    }
}
