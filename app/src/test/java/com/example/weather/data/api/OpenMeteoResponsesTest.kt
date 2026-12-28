package com.example.weather.data.api

import com.example.weather.data.model.WeatherLocation
import com.example.weather.data.model.isInJapan
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse

class OpenMeteoResponsesTest {
    @Test
    fun geocodingCountryCodeIsPreservedInSavedLocation() {
        val location = GeocodingResult(
            name = "シドニー",
            latitude = -33.86785,
            longitude = 151.20732,
            country = "オーストラリア",
            countryCode = "AU",
            admin1 = "ニューサウスウェールズ州",
        ).toWeatherLocation()

        assertEquals("AU", location.countryCode)
        assertFalse(location.isInJapan())
    }

    @Test
    fun aRainCodeWithNoRainInItsPeriodIsShownAsCloudy() {
        // Stamped 14:00 describes 13:00-14:00.
        val response = OpenMeteoResponse(
            hourly = OpenMeteoHourly(
                time = listOf("2026-12-28T13:00", "2026-12-28T14:00"),
                weatherCode = listOf(3, 61),
                precipitation = listOf(0.0, 0.0),
            ),
        )

        val hour = response.toSnapshot(WeatherLocation("ハイデルベルク", 49.4, 8.7, "DE")).hourly.first()

        assertEquals("2026-12-28T13:00", hour.time)
        assertEquals(3, hour.weatherCode)
        assertEquals(0.0, hour.precipitationMm)
    }
}
