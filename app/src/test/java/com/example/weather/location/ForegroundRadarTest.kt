package com.example.weather.location

import com.example.weather.data.model.LiveRadar
import com.example.weather.data.model.PresetLocations
import com.example.weather.data.model.RadarEcho
import com.example.weather.data.model.RadarObservation
import com.example.weather.data.model.WeatherLocation
import com.example.weather.ui.WeatherUiState
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ForegroundRadarTest {
    @Test fun startPublishesWithoutWaitingThenPollsFiveMinutesFromStartAndRetainsFailedObservation() = runBlocking {
        var now = 1_800_000_000_000L
        val wet = RadarObservation(now - 30_000L, RadarEcho.AT_POINT, 0.1)
        val readings = mutableListOf<LiveRadar>()
        val waits = mutableListOf<Long>()
        var attempts = 0
        try {
            pollForegroundRadar(
                location = PresetLocations.first(),
                previous = LiveRadar(PresetLocations[1], wet),
                observe = {
                    assertEquals(PresetLocations.first(), it)
                    if (++attempts == 1) {
                        // The UI is not blocked on JMA or the model forecast, and isn't
                        // showing a different city's earlier observation.
                        assertEquals(1, readings.size)
                        assertNull(readings.single().observation)
                        now += 4_000
                        wet
                    } else null
                },
                publish = { readings.add(it) },
                nowMillis = { now },
                elapsedMillis = { now },
                wait = {
                    waits.add(it)
                    if (waits.size == 2) throw CancellationException()
                    now += it
                },
            )
        } catch (_: CancellationException) {}
        assertEquals(listOf(296_000L, 300_000L), waits)
        assertEquals(wet, readings[1].observation)
        assertEquals(wet, readings[2].observation)
        assertTrue(readings[2].failed)
    }

    @Test fun newSelectionOrLostDeviceFixCannotShowAnotherLocationsRadar() {
        val tokyo = PresetLocations.first()
        val device = WeatherLocation("現在地", 35.7, 139.7)
        val state = WeatherUiState(
            selectedLocation = tokyo,
            selectionLoaded = true,
            liveRadar = LiveRadar(tokyo),
        )
        assertEquals(tokyo, state.readingForSelectedLocation()?.location)
        assertNull(state.copy(selectedLocation = PresetLocations[1]).readingForSelectedLocation())
        assertNull(state.copy(selectedLocation = device, liveRadar = LiveRadar(device)).radarTarget())
        assertEquals(device, state.copy(selectedLocation = device, verifiedLocation = device).radarTarget())
    }

    @Test fun germanPlacesPollRadarButHaveNoJapaneseRegionalForecast() {
        val heidelberg = WeatherLocation("Heidelberg", 49.40, 8.69, "DE")
        val state = WeatherUiState(selectedLocation = heidelberg, selectionLoaded = true)

        assertEquals(heidelberg, state.radarTarget())
        assertNull(state.regionalForecastTarget())
    }
}
