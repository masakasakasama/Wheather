package com.example.weather.data.api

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
}
