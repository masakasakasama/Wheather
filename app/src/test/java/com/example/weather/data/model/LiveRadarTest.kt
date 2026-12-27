package com.example.weather.data.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant

class LiveRadarTest {
    private val observedAt = Instant.parse("2026-12-15T22:00:00Z").toEpochMilli()
    private val location = PresetLocations.first()

    @Test fun isolatedWeakEchoAtThePointIsNotDiscardedAsDry() {
        val observation = observedRadarEcho(samples(0.1), observedAt)!!
        assertEquals(RadarEcho.AT_POINT, observation.echo)
        assertEquals("ごく弱い雨", RadarPrecipitation(observation.pointIntensity!!, observedAt).intensityLabel())
        assertEquals("07:00", observation.clockText())
    }

    @Test fun singleWeakPixelIsShownButNotCountedAsRaining() {
        assertFalse(observedRadarEcho(samples(0.1), observedAt)!!.raining)
    }

    @Test fun neighbouringRainIsNotReportedAtThePoint() {
        val observation = observedRadarEcho(
            samples(0.0) + RadarPixelSample(1, 1, 5.0), observedAt,
        )!!
        assertEquals(RadarEcho.NEARBY, observation.echo)
    }

    @Test fun unknownCentreOrInsufficientCoverageIsNotDry() {
        assertNull(observedRadarEcho(samples(null), observedAt))
        assertNull(observedRadarEcho(listOf(RadarPixelSample(0, 0, 0.0)), observedAt))
        assertEquals(RadarEcho.NOT_DETECTED, observedRadarEcho(samples(0.0), observedAt)?.echo)
    }

    @Test fun failedRefreshPreservesTimestampButStaleOrFutureFramesAreNotLive() {
        val wet = observedRadarEcho(samples(0.1), observedAt)!!
        val current = LiveRadar(location).updated(wet, observedAt + 120_000)
        val failed = current.updated(null, observedAt + 420_000)
        assertEquals(wet, failed.observation?.takeIf { it.isFresh(observedAt + 420_000) })
        assertTrue(failed.statusText(observedAt + 420_000).contains("更新できません"))
        assertNull(failed.observation?.takeIf { it.isFresh(observedAt + 600_001) })
        assertTrue(failed.statusText(observedAt + 600_001).contains("前回 07:00"))
        assertFalse(wet.isFresh(observedAt - 1))
        assertEquals(current.observation, current.updated(wet.copy(observedAtMillis = observedAt - 60_000), observedAt + 120_000).observation)
    }

    private fun samples(point: Double?) = buildList {
        for (dx in -1..1) for (dy in -1..1) {
            if (dx == 1 && dy == 1) continue
            add(RadarPixelSample(dx, dy, if (dx == 0 && dy == 0) point else 0.0))
        }
    }
}
