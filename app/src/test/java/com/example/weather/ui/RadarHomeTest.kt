package com.example.weather.ui

import com.example.weather.WeatherUiState
import com.example.weather.data.model.WeatherLocation
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

class RadarHomeTest {
    private val tokyo = WeatherLocation("東京", 35.68, 139.76, countryCode = "JP")

    @Test fun domesticSavedCityIsAvailableWithoutLocationPermission() {
        assertNull(WeatherUiState(selectedLocation = tokyo).radarMapLocation())
        assertEquals(tokyo, WeatherUiState(selectedLocation = tokyo, selectionLoaded = true).radarMapLocation())
    }

    @Test fun aPriorDeviceFixCannotMasqueradeAsARealCurrentLocation() {
        val prior = tokyo.copy(name = "現在地")
        val other = prior.copy(latitude = 35.71)
        val state = WeatherUiState(selectedLocation = prior, selectionLoaded = true)
        assertNull(state.radarMapLocation())
        assertNull(state.copy(verifiedLocation = other).radarMapLocation())
        assertEquals(prior, state.copy(verifiedLocation = prior).radarMapLocation())
    }

    @Test fun noDomesticRadarRequestIsMadeForAnOverseasPlace() {
        val abroad = WeatherLocation("Heidelberg", 49.4, 8.7, countryCode = "DE")
        assertNull(WeatherUiState(selectedLocation = abroad, selectionLoaded = true).radarMapLocation())
        val device = abroad.copy(name = "現在地")
        assertNull(WeatherUiState(selectedLocation = device, selectionLoaded = true, verifiedLocation = device).radarMapLocation())
    }

    @Test fun controlsKeepSupportedScalesAndDraggedMapMovesWithTheFinger() {
        val initial = RadarViewport()
        assertEquals(10, initial.zoom)
        assertEquals(initial, initial.zoomBy(2))
        val wide = initial.move(1, 2).zoomBy(-2).zoomBy(-2)
        assertEquals(RadarViewport(6), wide)
        assertEquals(wide, wide.zoomBy(-2))
        assertEquals(0 to 0, radarPanSteps(8f, 15f, 100f))
        assertEquals(-1 to 2, radarPanSteps(30f, -155f, 100f))
        assertEquals(1 to -1, radarPanSteps(-100f, 99f, 100f))
    }

    @Test fun aMissingCenterTileIsNotShownAsNoRain() {
        for (zoom in listOf(6, 8, 10)) {
            assertNull(validateRadar(zoom, true, 9))
            assertNotNull(validateRadar(zoom, false, 8))
            assertNotNull(validateRadar(zoom, false, 0))
        }
        assertNotNull(validateRadar(9, true, 9))
    }
}
