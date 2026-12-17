package com.example.weather.widget

import com.example.weather.data.cache.canPublish
import com.example.weather.data.cache.widgetState
import com.example.weather.data.model.CurrentWeather
import com.example.weather.data.model.WeatherLocation
import com.example.weather.data.model.WeatherSnapshot
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.yield
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue

class WidgetContinuityTest {
    private val old = WeatherLocation("現在地", 40.0, -80.0)
    private val moved = old.copy(latitude = 40.25)
    private val pin = WeatherLocation("London", 51.5, -0.1)
    private fun snapshot(place: WeatherLocation, time: Long = 100L) = WeatherSnapshot(
        place, CurrentWeather(18.0, weatherCode = 0, precipitationMm = 0.0, time = null),
        hourly = emptyList(), daily = emptyList(), updatedAtMillis = time,
    )

    @Test
    fun delayedForecastKeepsPreviousWeatherUntilComplete() = runBlocking {
        val cached = snapshot(old)
        val network = CompletableDeferred<WeatherSnapshot>()
        var latest = cached
        val loading = launch {
            val result = network.await()
            if (canPublish(moved, moved, result, latest)) latest = result
        }
        yield()
        val first = widgetState(moved, latest, null, false, false, 101)
        assertSame(cached, first.snapshot)
        assertEquals("前回・地名未取得", first.placeLabel())
        val fresh = snapshot(moved, 130)
        network.complete(fresh)
        loading.join()
        val updated = widgetState(moved, latest, null, false, false, 131)
        assertSame(fresh, updated.snapshot)
        assertEquals("現在地", updated.placeLabel())
    }

    @Test
    fun failureOrUnavailableLocationNeverRestampsOrClearsData() {
        val saved = snapshot(old)
        for (failure in listOf(true, false)) {
            val model = widgetState(old, saved, null, failure, !failure, 150)
            assertSame(saved, model.snapshot)
            assertTrue(model.failed)
            assertEquals("前回・地名未取得", model.placeLabel())
            assertEquals(100L, model.snapshot?.updatedAtMillis)
        }
    }

    @Test
    fun preferMatchingBackupAndNeverPutTheNewNameOnAnotherCity() {
        val named = snapshot(pin)
        val cached = snapshot(old)
        val returning = widgetState(moved, named, cached, false, false, 101)
        assertSame(cached, returning.snapshot)
        val otherCity = pin.copy(name = "Paris", latitude = 48.86, longitude = 2.35)
        val switching = widgetState(otherCity, named, cached, false, false, 101)
        assertSame(named, switching.snapshot)
        assertEquals("前回：London", switching.placeLabel())
        val fixed = widgetState(pin, named, cached, false, true, 101)
        assertEquals("London", fixed.placeLabel())
        assertFalse(fixed.previous)
    }

    @Test
    fun rejectsOldOutOfOrderAndWrongLocationResultsIncludingSmallMoves() {
        val fresh = snapshot(moved, 150)
        assertFalse(canPublish(moved, moved, snapshot(moved, 100), fresh))
        assertFalse(canPublish(moved, moved, snapshot(old, 160), fresh))
        assertFalse(canPublish(pin, moved, snapshot(moved, 160), fresh))
        val nearby = moved.copy(latitude = moved.latitude + 0.0001)
        assertFalse(canPublish(nearby, moved, snapshot(moved, 160), fresh))
        assertTrue(canPublish(moved, moved, snapshot(moved, 160), fresh))
    }

    @Test
    fun emptyOnlyBeforeFirstSuccessAndOldDataMarkedAsPrevious() {
        val empty = widgetState(pin, null, null, true, false, 0)
        assertNull(empty.snapshot)
        assertTrue(empty.failed)
        val aged = widgetState(pin, snapshot(pin), null, false, false, 100 + 2 * 60 * 60_000L)
        assertTrue(aged.previous)
        assertEquals("前回：London", aged.placeLabel())
    }
}
