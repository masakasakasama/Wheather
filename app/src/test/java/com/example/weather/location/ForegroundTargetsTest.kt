package com.example.weather.location

import com.example.weather.data.model.PresetLocations
import com.example.weather.data.model.WeatherLocation
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.take
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class ForegroundTargetsTest {
    private val previous = WeatherLocation("現在地", 40.0, -80.0)
    private val moved = DeviceFix(previous.copy(latitude = 40.2), approximate = false)
    private val pinned = PresetLocations.first()

    @Test
    fun rejectsStaleFutureAndInaccurateFixes() {
        val now = 100_000_000_000L
        assertTrue(usableFix(now, now, 5f))
        assertTrue(usableFix(now, now - 30_000_000_000L, 3_000f))
        assertFalse(usableFix(now, now - 30_000_000_001L, 5f))
        assertFalse(usableFix(now, now + 1, 5f))
        assertFalse(usableFix(now, 0, 5f))
        listOf(Float.NaN, -1f, 0f, 3_001f).forEach { assertFalse(usableFix(now, now, it)) }
    }

    @Test
    fun deviceIsMeasuredImmediatelyAndEveryFifteenMinutes() = runBlocking {
        val waits = mutableListOf<Long>()
        val fixes = listOf(moved, DeviceFix(previous, approximate = true)).iterator()
        val events = foregroundTargets(false, { previous }, { fixes.next() }, { waits += it }, { 0L })
            .take(4).toList()
        assertEquals(
            listOf(RefreshTarget.Locating, RefreshTarget.Current(moved),
                RefreshTarget.Locating, RefreshTarget.Current(DeviceFix(previous, true))),
            events,
        )
        assertEquals(listOf(900_000L), waits)
    }

    @Test
    fun slowMeasurementDoesNotDelayNextFifteenMinuteTick() = runBlocking {
        var now = 0L
        val starts = mutableListOf<Long>()
        foregroundTargets(
            requestDevice = false,
            selected = { previous },
            locate = { starts += now; now += 15_000L; moved },
            wait = { now += it },
            elapsedMillis = { now },
        ).take(6).toList()
        assertEquals(listOf(0L, 900_000L, 1_800_000L), starts)
    }

    @Test
    fun failureNeverTreatsPreviousCoordinatesAsFreshAndRetries() = runBlocking {
        var attempts = 0
        val events = foregroundTargets(false, { previous }, { if (++attempts == 1) null else moved }, {})
            .take(4).toList()
        assertEquals(RefreshTarget.Unavailable(previous), events[1])
        assertEquals(RefreshTarget.Current(moved), events.last())
    }

    @Test
    fun firstLaunchDiffersFromPinningFirstPresetWithoutForecast() = runBlocking {
        val initial = foregroundTargets(false, { null }, { moved }).take(2).toList()
        assertEquals(RefreshTarget.Current(moved), initial.last())
        val fixed = foregroundTargets(false, { pinned }, { error("Pinned cities never request GPS") }, {})
            .take(2).toList()
        assertEquals(List(2) { RefreshTarget.Pinned(pinned) }, fixed)
    }

    @Test
    fun failedExplicitSwitchDoesNotReplacePinnedCity() = runBlocking {
        val events = foregroundTargets(true, { pinned }, { null }, {}).take(3).toList()
        assertEquals(RefreshTarget.Unavailable(pinned), events[1])
        assertEquals(RefreshTarget.Pinned(pinned), events.last())
    }

    @Test
    fun stoppingCancelsInflightRequestAndResumeMeasuresAgain() = runBlocking {
        val pending = CompletableDeferred<DeviceFix>()
        val started = CompletableDeferred<Unit>()
        val events = mutableListOf<RefreshTarget>()
        val job = launch {
            foregroundTargets(false, { previous }, { started.complete(Unit); pending.await() }).toList(events)
        }
        started.await()
        job.cancelAndJoin()
        pending.complete(moved)
        assertEquals(listOf<RefreshTarget>(RefreshTarget.Locating), events)
        val resumed = foregroundTargets(false, { previous }, { moved }).take(2).toList()
        assertEquals(RefreshTarget.Current(moved), resumed.last())
    }
}
