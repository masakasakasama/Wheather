package com.example.weather.ui

import com.example.weather.data.model.CurrentWeather
import com.example.weather.data.model.LiveRadar
import com.example.weather.data.model.WeatherLocation
import com.example.weather.data.model.WeatherSnapshot
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class WeatherUiStateTest {
    private val device = WeatherLocation("現在地", 35.0, 139.0, "JP")
    private val moved = device.copy(latitude = 35.1)

    private fun state(shown: WeatherLocation?) = WeatherUiState(
        snapshot = shown?.let {
            WeatherSnapshot(
                location = it,
                current = CurrentWeather(null, weatherCode = null, precipitationMm = null, time = null),
                hourly = emptyList(),
                daily = emptyList(),
                updatedAtMillis = 0L,
            )
        },
        selectedLocation = moved,
        verifiedLocation = moved,
        selectionLoaded = true,
        liveRadar = LiveRadar(moved),
    )

    @Test
    fun aMovedDeviceShowsThePreviousPlaceWithoutTheNewRadar() {
        val state = state(shown = device)

        assertTrue(state.showsPreviousPlace)
        assertNull(state.readingForSelectedLocation())
    }

    @Test
    fun theForecastOfTheSelectedPlaceGetsItsRadar() {
        // Within about a kilometre it still counts as the same forecast place.
        for (shown in listOf(moved, moved.copy(latitude = 35.1001), null)) {
            val state = state(shown)

            assertFalse(state.showsPreviousPlace)
            assertEquals(LiveRadar(moved), state.readingForSelectedLocation())
        }
    }
}
