package com.example.weather.data.model

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse

class TemperatureModelSelectionTest {
    @Test
    fun japanUsesJma() {
        val ids = temperatureModelsFor(WeatherLocation("東京", 35.68, 139.76, "JP")).map { it.apiId }
        assertEquals(listOf("jma_seamless", "ecmwf_ifs025", "gfs_seamless"), ids)
    }

    @Test
    fun germanyUsesDwdIconAndNoJma() {
        val ids = temperatureModelsFor(WeatherLocation("Heidelberg", 49.41, 8.69, "DE")).map { it.apiId }
        assertEquals(listOf("icon_seamless", "ecmwf_ifs025", "meteofrance_seamless"), ids)
    }

    @Test
    fun northAmericaUsesGfsAndGem() {
        val ids = temperatureModelsFor(WeatherLocation("New York", 40.71, -74.0, "US")).map { it.apiId }
        assertEquals(listOf("gfs_seamless", "ecmwf_ifs025", "gem_seamless"), ids)
    }

    @Test
    fun elsewhereUsesGlobalModelsWithoutJma() {
        val ids = temperatureModelsFor(WeatherLocation("Manila", 14.6, 120.98, "PH")).map { it.apiId }
        assertFalse("jma_seamless" in ids)
        assertEquals(3, ids.size)
    }
}
