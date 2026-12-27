package com.example.weather.widget

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.stringPreferencesKey
import com.example.weather.data.cache.WeatherCache
import com.example.weather.data.cache.WidgetMode.BASE
import com.example.weather.data.cache.WidgetMode.CURRENT
import com.example.weather.data.model.CurrentWeather
import com.example.weather.data.model.TemperatureAccuracyState
import com.example.weather.data.model.WeatherLocation
import com.example.weather.data.model.WeatherSnapshot
import com.example.weather.data.model.identityKey
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Exercise the actual DataStore transactions/flows with a deterministic in-memory backing store. */
class WidgetLocationTest {
    private val preferences = object : DataStore<Preferences> {
        override val data = MutableStateFlow(emptyPreferences())
        override suspend fun updateData(transform: suspend (Preferences) -> Preferences): Preferences =
            transform(data.value).also { data.value = it }
    }
    private val cache = WeatherCache(preferences, Json)
    private val widgets = cache.widgets
    private val gps = WeatherLocation("現在地", 35.0, 139.0)
    private val base = WeatherLocation("京都", 35.0, 135.8)
    private val other = WeatherLocation("金沢", 36.55, 136.6)
    private val now = System.currentTimeMillis()
    private val places = listOf(gps, base, other)

    private fun reading(place: WeatherLocation, temp: Double = 8.0, time: Long = now) = WeatherSnapshot(
        place, CurrentWeather(temp, weatherCode = 0, precipitationMm = 0.0, time = null),
        hourly = emptyList(), daily = emptyList(), updatedAtMillis = time,
    )

    private suspend fun saveSnapshot(snapshot: WeatherSnapshot) {
        preferences.edit { it[stringPreferencesKey("weather_snapshot")] = Json.encodeToString(snapshot) }
    }

    private suspend fun setup() {
        cache.saveLocations(places)
        assertTrue(widgets.configure(mapOf(10 to BASE, 11 to CURRENT, 12 to BASE), base.identityKey()))
    }

    @Test fun upgradeNeverShowsAPinnedAppTabAsCurrent() = runBlocking {
        cache.saveLocation(other)
        saveSnapshot(reading(other))
        assertNull(widgets.settings().base)
        assertEquals(CURRENT, widgets.settings().mode(1))
        assertNull(widgets.state(1).first().snapshot)
        assertEquals("現在地", widgets.state(1).first().placeLabel())
        preferences.edit { it[stringPreferencesKey("widget_last_device")] = Json.encodeToString(reading(gps)) }
        assertEquals(gps, widgets.state(1).first().snapshot?.location)
        assertEquals("前回・地名未取得", widgets.state(1).first().placeLabel())
        assertEquals(other, cache.readLocationOnce())
    }

    @Test fun mixedProvidersAndRestartsKeepOneBaseAndIndependentModes() = runBlocking {
        setup()
        val restored = WeatherCache(preferences, Json).widgets
        assertEquals(BASE, restored.settings().mode(10))
        assertEquals(CURRENT, restored.settings().mode(11))
        assertEquals(CURRENT, restored.settings().mode(99))
        assertEquals(base, restored.settings().base)
        assertEquals(listOf(base, other), restored.settings().places)
        restored.configure(mapOf(10 to CURRENT), null) // onDelete, then ID reused.
        assertEquals(CURRENT, widgets.settings().mode(10))
        assertEquals(BASE, widgets.settings().mode(12))
        assertEquals(base, widgets.settings().base)
    }

    @Test fun rejectsUnsetGpsAndUnknownBaseWithoutPartialWrite() = runBlocking {
        cache.saveLocations(places)
        for (key in listOf(null, gps.identityKey(), "missing")) {
            assertFalse(widgets.configure(mapOf(10 to BASE), key))
            assertEquals(CURRENT, widgets.settings().mode(10))
            assertNull(widgets.settings().base)
        }
    }

    @Test fun workerDoesNotChangeAppTabSnapshotOrOtherLane() = runBlocking {
        setup()
        cache.saveLocation(other)
        saveSnapshot(reading(other))
        val current = widgets.begin(CURRENT)!!
        val home = widgets.begin(BASE)!!
        widgets.finish(home, base, reading(base, 21.0))
        widgets.finish(current, gps, reading(gps))
        assertEquals(gps, widgets.state(11).first().snapshot?.location)
        assertEquals("現在地", widgets.state(11).first().placeLabel())
        assertEquals("拠点・京都", widgets.state(10).first().placeLabel())
        assertEquals(21.0, widgets.state(12).first().snapshot?.current?.temperatureC)
        assertEquals(other, cache.readLocationOnce())
        assertEquals(other, cache.snapshot.first()?.location)
    }

    @Test fun sharedBaseFollowsExplicitChangeNotReorderingAndRejectsLateResult() = runBlocking {
        setup()
        val old = widgets.begin(BASE)!!
        cache.saveLocations(places.reversed())
        assertEquals(base, widgets.settings().base)
        widgets.configure(emptyMap(), other.identityKey())
        widgets.finish(old, base, reading(base))
        for (id in listOf(10, 12)) {
            assertNull(widgets.state(id).first().snapshot)
            assertEquals("拠点・金沢", widgets.state(id).first().placeLabel())
        }
        assertEquals(CURRENT, widgets.settings().mode(11))
        widgets.finish(widgets.begin(BASE)!!, other, reading(other))
        assertEquals(other, widgets.state(12).first().snapshot?.location)
    }

    @Test fun deletedBaseDoesNotSwitchToCurrentFirstOrAnyOtherCity() = runBlocking {
        setup()
        widgets.finish(widgets.begin(BASE)!!, base, reading(base))
        cache.saveLocations(listOf(gps, other))
        assertNull(widgets.settings().base)
        assertEquals(BASE, widgets.settings().mode(10))
        assertEquals("拠点未設定", widgets.state(10).first().placeLabel())
        assertNull(widgets.state(10).first().snapshot)
        assertNull(widgets.begin(BASE))
    }

    @Test fun immediateCacheThenRefreshAndFailureAreIsolated() = runBlocking {
        setup()
        widgets.finish(widgets.begin(CURRENT)!!, gps, reading(gps))
        widgets.finish(widgets.begin(BASE)!!, base, reading(base))
        val next = widgets.begin(CURRENT)!!
        assertEquals(gps, widgets.state(11).first().snapshot?.location)
        widgets.finish(next, null, null)
        assertTrue(widgets.state(11).first().previous)
        assertFalse(widgets.state(10).first().failed)
        assertEquals("前回・地名未取得", widgets.state(11).first().placeLabel())
        val moved = gps.copy(latitude = 40.0)
        widgets.finish(widgets.begin(CURRENT)!!, moved, reading(moved, 12.0))
        assertEquals(moved, widgets.state(11).first().snapshot?.location)
        assertFalse(widgets.state(11).first().previous)
        widgets.finish(widgets.begin(BASE)!!, base, null)
        assertEquals("拠点・前回：京都", widgets.state(12).first().placeLabel())
        assertFalse(widgets.state(11).first().failed)
    }

    @Test fun staleJobsAndWrongCoordinatesCantOverwriteNewerFix() = runBlocking {
        val old = widgets.begin(CURRENT)!!
        val moved = gps.copy(latitude = 40.0)
        widgets.finish(widgets.begin(CURRENT)!!, moved, reading(moved))
        widgets.finish(old, gps, reading(gps, time = now + 100))
        widgets.finish(widgets.begin(CURRENT)!!, moved, reading(gps, time = now + 200))
        widgets.finish(widgets.begin(CURRENT)!!, gps, reading(gps, time = now - 100))
        assertEquals(moved, widgets.state(11).first().snapshot?.location)
    }

    @Test fun appUpdatesMatchingLaneOnlyAndStoredFixNeverBecomesFresh() = runBlocking {
        setup()
        val old = widgets.begin(CURRENT)!!
        cache.saveLocation(gps)
        assertTrue(cache.saveSnapshotAndTemperatureAccuracy(gps, reading(gps), TemperatureAccuracyState()))
        widgets.finish(old, null, null)
        assertFalse(widgets.state(11).first().failed)
        cache.markFailed(gps)
        cache.saveSnapshotAndTemperatureAccuracy(gps, reading(gps, 12.0), TemperatureAccuracyState(), publishWidget = false)
        assertEquals("前回・地名未取得", widgets.state(11).first().placeLabel())
        assertEquals(8.0, widgets.state(11).first().snapshot?.current?.temperatureC)
        cache.saveLocation(base)
        assertTrue(cache.saveSnapshotAndTemperatureAccuracy(base, reading(base), TemperatureAccuracyState()))
        cache.saveLocation(other)
        assertTrue(cache.saveSnapshotAndTemperatureAccuracy(other, reading(other), TemperatureAccuracyState()))
        assertEquals(base, widgets.state(10).first().snapshot?.location)
        assertEquals(gps, widgets.state(11).first().snapshot?.location)
    }

    @Test fun upgradeResolvesLegacyReadingWithoutClaimingAFixOrChangingItsTime() = runBlocking {
        cache.saveLocation(other)
        saveSnapshot(reading(other))
        preferences.edit { it[stringPreferencesKey("widget_last_device")] = Json.encodeToString(reading(gps)) }
        assertTrue(widgets.resolveCurrentName { assertEquals(gps, it); "台東区" })
        val state = widgets.state(1).first()
        assertEquals("前回：台東区", state.placeLabel())
        assertTrue(state.previous)
        assertEquals(now, state.snapshot?.updatedAtMillis)
        assertEquals(other, cache.readLocationOnce())
        assertEquals(other, cache.snapshot.first()?.location)
    }

    @Test fun bothSizesAndNewIdsRestoreTheNameOnFirstReadWithoutChangingModes() = runBlocking {
        setup()
        widgets.finish(widgets.begin(CURRENT)!!, gps, reading(gps))
        widgets.finish(widgets.begin(BASE)!!, base, reading(base))
        assertTrue(widgets.resolveCurrentName { " 新宿区 " })
        val restored = WeatherCache(preferences, Json).widgets
        assertFalse(restored.resolveCurrentName { error("A successful name should be reused") })
        for (id in listOf(11, 89)) {
            val first = restored.state(id).first()
            assertEquals("新宿区", first.placeLabel())
            assertFalse(first.previous)
            assertEquals("現在地", first.snapshot?.location?.name)
        }
        assertEquals("拠点・京都", restored.state(10).first().placeLabel())
        assertNull(restored.state(10).first().devicePlaceName)
        assertEquals(BASE, restored.settings().mode(12))
    }

    @Test fun failedAndPlaceholderNamesRetryAtIdenticalCoordinatesAndAfterGpsFailure() = runBlocking {
        assertFalse(widgets.resolveCurrentName { error("Nothing to resolve") })
        widgets.finish(widgets.begin(CURRENT)!!, gps, reading(gps))
        for (bad in listOf(null, "", "  ", "現在地", "前回の地点")) {
            assertFalse(widgets.resolveCurrentName { bad })
            assertNull(widgets.state(11).first().devicePlaceName)
        }
        widgets.finish(widgets.begin(CURRENT)!!, null, null)
        assertTrue(widgets.resolveCurrentName { "大阪市" })
        assertEquals("前回：大阪市", widgets.state(11).first().placeLabel())
        widgets.finish(widgets.begin(CURRENT)!!, gps, reading(gps, 10.0, now + 50))
        assertEquals("大阪市", widgets.state(11).first().placeLabel())
        assertEquals(10.0, widgets.state(11).first().snapshot?.current?.temperatureC)
    }

    @Test fun movementNeverPutsTheNewNameOnOldWeatherOrViceVersa() = runBlocking {
        widgets.finish(widgets.begin(CURRENT)!!, gps, reading(gps))
        assertTrue(widgets.resolveCurrentName { "横浜市" })
        val next = widgets.begin(CURRENT)!!
        val moved = gps.copy(latitude = 40.0)
        assertTrue(widgets.markPreviousIfMoved(next, moved))
        assertEquals("前回：横浜市", widgets.state(11).first().placeLabel())
        widgets.finish(next, moved, null)
        assertEquals("前回：横浜市", widgets.state(11).first().placeLabel())
        widgets.finish(widgets.begin(CURRENT)!!, moved, reading(moved, 15.0, now + 1))
        assertFalse(widgets.markPreviousIfMoved(next, gps))
        assertEquals("現在地", widgets.state(11).first().placeLabel())
        assertFalse(widgets.resolveCurrentName { null })
        assertTrue(widgets.resolveCurrentName { assertEquals(moved, it); "盛岡市" })
        assertEquals("盛岡市", widgets.state(11).first().placeLabel())
        assertEquals(15.0, widgets.state(11).first().snapshot?.current?.temperatureC)
    }

    @Test fun delayedLookupNeverBlocksCachedDisplayOrOverwritesANewerAppLocation() = runBlocking {
        widgets.finish(widgets.begin(CURRENT)!!, gps, reading(gps))
        val started = CompletableDeferred<Unit>()
        val name = CompletableDeferred<String>()
        val pending = async {
            widgets.resolveCurrentName { started.complete(Unit); name.await() }
        }
        started.await()
        assertEquals(gps, widgets.state(11).first().snapshot?.location)
        val moved = gps.copy(longitude = gps.longitude + 0.0001)
        cache.saveLocation(moved)
        assertTrue(cache.saveSnapshotAndTemperatureAccuracy(moved, reading(moved), TemperatureAccuracyState()))
        name.complete("古い市")
        assertFalse(pending.await())
        assertNull(widgets.state(11).first().devicePlaceName)
        assertTrue(widgets.resolveCurrentName { "新しい市" })
        assertEquals("新しい市", widgets.state(11).first().placeLabel())
    }

    @Test fun agedWeatherRetainsItsRealNameAndStaleMarker() = runBlocking {
        widgets.finish(widgets.begin(CURRENT)!!, gps, reading(gps, time = now - 7_200_000L))
        assertTrue(widgets.resolveCurrentName { "福岡市" })
        assertEquals("前回：福岡市", widgets.state(11).first().placeLabel())
        assertFalse(widgets.state(11).first().failed)
    }

    @Test fun refreshPlanDeduplicatesWidgetsAndSkipsAlreadyRefreshingSource() = runBlocking {
        setup()
        val config = widgets.settings()
        val active = listOf(10, 11, 12, 13)
        assertEquals(setOf(BASE, CURRENT), config.needed(active, null))
        assertEquals(setOf(BASE), config.needed(active, gps))
        assertEquals(setOf(CURRENT), config.needed(active, base))
        assertEquals(setOf(BASE, CURRENT), config.needed(active, other))
        assertEquals(emptySet(), config.needed(emptyList(), null))
        assertEquals(setOf(BASE), config.needed(listOf(10, 12), null))
    }
}
