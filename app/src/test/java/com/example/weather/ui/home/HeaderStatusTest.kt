package com.example.weather.ui.home

import com.example.weather.data.model.CurrentWeather
import com.example.weather.data.model.WeatherLocation
import com.example.weather.data.model.WeatherSnapshot
import com.example.weather.ui.WeatherUiState
import kotlin.test.Test
import kotlin.test.assertEquals

class HeaderStatusTest {
    private val minute = 60_000L
    private val now = 10_000 * 24 * 60 * minute
    private val tokyo = WeatherLocation("東京", 35.69, 139.69, "JP")
    private val device = WeatherLocation("現在地", 35.0, 139.0, "JP")
    private val moved = device.copy(latitude = 35.1)

    private fun state(
        place: WeatherLocation = tokyo,
        ageMinutes: Long? = 3,
        shown: WeatherLocation = place,
    ) = WeatherUiState(
        snapshot = ageMinutes?.let { snapshot(shown, now - it * minute) },
        selectedLocation = place,
        verifiedLocation = place,
    )

    private fun status(state: WeatherUiState) = headerStatus(state, now)

    @Test
    fun withoutAForecast() {
        val empty = state(ageMinutes = null)

        assertEquals(HeaderStatus("現在地を確認中…"), status(empty.copy(isLocating = true, isRefreshing = true)))
        assertEquals(
            HeaderStatus("現在地を取得できません"),
            status(state(device, ageMinutes = null).copy(verifiedLocation = null, isRefreshing = true)),
        )
        assertEquals(HeaderStatus("更新中…"), status(empty.copy(isRefreshing = true)))
        assertEquals(HeaderStatus("天気更新 --"), status(empty))
    }

    @Test
    fun aCurrentForecast() {
        assertEquals(HeaderStatus("天気更新 3分前"), status(state()))
        assertEquals(HeaderStatus("天気更新 3分前・更新中…"), status(state().copy(isRefreshing = true)))
        assertEquals(
            HeaderStatus("おおよその位置・天気 3分前"),
            status(state(device).copy(approximate = true)),
        )
        // Approximate is about the device location only.
        assertEquals(HeaderStatus("天気更新 3分前"), status(state().copy(approximate = true)))
    }

    @Test
    fun anOldForecastLeadsWithItsAge() {
        assertEquals(HeaderStatus("天気更新 14分前"), status(state(ageMinutes = 14)))
        assertEquals(HeaderStatus("古い予報 15分前", old = true), status(state(ageMinutes = 15)))
        assertEquals(
            HeaderStatus("古い予報 3時間前・更新中…", old = true),
            status(state(ageMinutes = 180).copy(isRefreshing = true)),
        )
        assertEquals(
            HeaderStatus("古い予報 3時間前・現在地確認中…", old = true),
            status(state(device, ageMinutes = 180).copy(isLocating = true, isRefreshing = true, approximate = true)),
        )
        assertEquals(
            HeaderStatus("古い予報 3時間前・現在地不明", old = true),
            status(state(device, ageMinutes = 180).copy(verifiedLocation = null, isRefreshing = true)),
        )
        assertEquals(HeaderStatus("古い予報 47時間前", old = true), status(state(ageMinutes = 48 * 60 - 1)))
        assertEquals(HeaderStatus("古い予報 2日前", old = true), status(state(ageMinutes = 48 * 60)))
    }

    @Test
    fun thePreviousPlaceComesFirst() {
        assertEquals(
            HeaderStatus("前回の地点の予報・更新中…", old = true),
            status(state(moved, shown = device).copy(isRefreshing = true, approximate = true)),
        )
        assertEquals(
            HeaderStatus("前回の地点の予報", old = true),
            status(state(moved, ageMinutes = 180, shown = device)),
        )
    }

    @Test
    fun theFetchTimeReadsAsASentence() {
        assertEquals("たった今取得した予報", fetchedForecastText(now, now))
        assertEquals("3時間前に取得した予報", fetchedForecastText(now - 180 * minute, now))
    }

    private fun snapshot(location: WeatherLocation, updatedAt: Long) = WeatherSnapshot(
        location = location,
        current = CurrentWeather(null, weatherCode = null, precipitationMm = null, time = null),
        hourly = emptyList(),
        daily = emptyList(),
        updatedAtMillis = updatedAt,
    )
}
