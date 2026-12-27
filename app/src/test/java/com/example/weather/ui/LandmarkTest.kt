package com.example.weather.ui

import com.example.weather.data.model.WeatherLocation
import com.example.weather.data.model.WeatherScene
import com.example.weather.data.model.weatherScene
import com.example.weather.ui.home.flagEmoji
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
        assertEquals(Landmark.NONE, landmarkFor(WeatherLocation("大阪",34.69,135.50,"JP")))
    }

    @Test fun savedCityNamesAndLegacyFlags() {
        val syd = WeatherLocation("シドニー", -33.8688, 151.2093)
        val munich = WeatherLocation("ミュンヘン", 48.14, 11.58)
        for (name in listOf("シドニー", "Sydney (New South Wales)", "Sydney, Australia")) {
            assertEquals(Landmark.SYDNEY, landmarkFor(syd.copy(name = name)))
            assertEquals("🇦🇺", syd.copy(name = name).flagEmoji())
        }
        for (name in listOf("ミュンヘン", "München", "Munich (Bavaria)")) {
            assertEquals(Landmark.MUNICH, landmarkFor(munich.copy(name = name)))
            assertEquals("🇩🇪", munich.copy(name = name).flagEmoji())
        }
        assertEquals(Landmark.NONE, landmarkFor(syd.copy(name = "現在地")))
        assertEquals(Landmark.NONE, landmarkFor(munich.copy(name = "現在地")))
        val canada = WeatherLocation("Sydney", 46.14, -60.19, "CA")
        assertEquals(Landmark.NONE, landmarkFor(canada))
        assertEquals("🇨🇦", canada.flagEmoji())
    }

    @Test fun cityDisplayNamesAndSnow() {
        assertEquals("Munich", WeatherLocation("ミュンヘン",48.14,11.58).displayCity())
        assertEquals("Heidelberg", WeatherLocation("ハイデルベルグ",49.41,8.69).displayCity())
        assertEquals("Sydney", WeatherLocation("シドニー", -33.87,151.21).displayCity())
        assertEquals("東京", WeatherLocation("東京",35.68,139.7).displayCity())
        for (code in listOf(71,73,75,77)) assertEquals(WeatherScene.SNOW, weatherScene(code))
        for (code in listOf(85,86)) assertEquals(WeatherScene.SNOW_SHOWER, weatherScene(code))
        assertEquals(WeatherScene.RAIN, weatherScene(61))
    }
}
