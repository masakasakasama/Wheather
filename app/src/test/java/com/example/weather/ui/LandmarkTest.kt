package com.example.weather.ui

import com.example.weather.data.model.WeatherLocation
import kotlin.test.Test
import kotlin.test.assertEquals

class LandmarkTest {
    @Test fun onlyExplicitSavedCitiesUseLandmarks() {
        val tokyo = WeatherLocation("東京", 35.69, 139.69, "JP")
        val hd = WeatherLocation("ハイデルベルク (ドイツ)", 49.41, 8.69, "DE")
        assertEquals(Landmark.TOKYO, landmarkFor(tokyo))
        assertEquals(Landmark.HEIDELBERG, landmarkFor(hd))
        assertEquals(Landmark.HEIDELBERG, landmarkFor(hd.copy(name="Heidelberg")))
        assertEquals(Landmark.NONE, landmarkFor(tokyo.copy(name="現在地")))
        assertEquals(Landmark.NONE, landmarkFor(hd.copy(name="現在地")))
        assertEquals(Landmark.NONE, landmarkFor(hd.copy(latitude=-26.5, longitude=28.36)))
        assertEquals(Landmark.NONE, landmarkFor(WeatherLocation("ミュンヘン",48.14,11.58,"DE")))
    }
}
