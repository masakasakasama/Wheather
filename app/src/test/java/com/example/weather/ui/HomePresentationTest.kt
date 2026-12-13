package com.example.weather.ui

import com.example.weather.data.model.RadarNowcastStep
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class HomePresentationTest {
    @Test
    fun windDirectionUses16PointCompass() {
        assertEquals("北", HomePresentation.windDirectionLabel(0))
        assertEquals("北", HomePresentation.windDirectionLabel(360))
        assertEquals("北", HomePresentation.windDirectionLabel(354))
        assertEquals("北北東", HomePresentation.windDirectionLabel(22))
        assertEquals("東", HomePresentation.windDirectionLabel(90))
        assertEquals("南西", HomePresentation.windDirectionLabel(225))
        assertEquals("北北西", HomePresentation.windDirectionLabel(337))
        assertEquals("西", HomePresentation.windDirectionLabel(-90))
        assertNull(HomePresentation.windDirectionLabel(null))
    }

    @Test
    fun rangeFractionIsClampedAndHandlesFlatRange() {
        assertEquals(0f, HomePresentation.rangeFraction(2.0, 2.0, 12.0))
        assertEquals(1f, HomePresentation.rangeFraction(12.0, 2.0, 12.0))
        assertEquals(0.5f, HomePresentation.rangeFraction(7.0, 2.0, 12.0))
        assertEquals(1f, HomePresentation.rangeFraction(20.0, 2.0, 12.0))
        assertEquals(0.5f, HomePresentation.rangeFraction(5.0, 5.0, 5.0))
    }

    @Test
    fun nowcastBarsShowDrizzleAndScaleLogarithmically() {
        assertEquals(0f, HomePresentation.nowcastBarFraction(null))
        assertEquals(0f, HomePresentation.nowcastBarFraction(0.0))
        val drizzle = HomePresentation.nowcastBarFraction(0.1)
        val moderate = HomePresentation.nowcastBarFraction(5.0)
        val extreme = HomePresentation.nowcastBarFraction(80.0)
        assertTrue(drizzle > 0f)
        assertTrue(moderate > drizzle)
        assertTrue(extreme > 0.999f)
        assertTrue(HomePresentation.nowcastBarFraction(200.0) > 0.999f)
    }

    @Test
    fun hourlyProbabilityDistinguishesMissingFromLow() {
        assertEquals("--", HomePresentation.hourlyProbabilityLabel(null))
        assertEquals("", HomePresentation.hourlyProbabilityLabel(5))
        assertEquals("10%", HomePresentation.hourlyProbabilityLabel(10))
        assertEquals("76%", HomePresentation.hourlyProbabilityLabel(76))
    }

    @Test
    fun dateLabels() {
        assertEquals("水", HomePresentation.weekdayLabel("2026-12-09"))
        assertEquals("12/9", HomePresentation.shortDate("2026-12-09"))
        assertEquals(1, HomePresentation.weekendKind("2026-12-12"))
        assertEquals(2, HomePresentation.weekendKind("2026-12-13"))
        assertEquals(0, HomePresentation.weekendKind("2026-12-14"))
        assertEquals("", HomePresentation.weekdayLabel("broken"))
    }

    @Test
    fun placeLabelPrefersMunicipality() {
        assertEquals("渋谷区", HomePresentation.placeLabel("渋谷区", "神南", null, "東京都"))
        assertEquals("神南", HomePresentation.placeLabel(" ", "神南", null, "東京都"))
        assertEquals("東京都", HomePresentation.placeLabel(null, null, "", "東京都"))
        assertNull(HomePresentation.placeLabel(null, null, null, null))
    }

    @Test
    fun temperatureLabelRounds() {
        assertEquals("11°", HomePresentation.temperatureLabel(10.6))
        assertEquals("-3°", HomePresentation.temperatureLabel(-2.6))
        assertEquals("--°", HomePresentation.temperatureLabel(null))
    }

    @Test
    fun flagEmojiFromCountryCode() {
        assertEquals("\uD83C\uDDE9\uD83C\uDDEA", HomePresentation.flagEmoji("DE"))
        assertEquals("\uD83C\uDDEF\uD83C\uDDF5", HomePresentation.flagEmoji("jp"))
        assertNull(HomePresentation.flagEmoji(null))
        assertNull(HomePresentation.flagEmoji("DEU"))
        assertNull(HomePresentation.flagEmoji("1A"))
    }

    @Test
    fun swipeNeedsQuarterWidthOrFling() {
        val width = 1000f
        val fling = 2000f
        assertEquals(1, HomePresentation.swipeDirection(-260f, 0f, width, fling))
        assertEquals(-1, HomePresentation.swipeDirection(260f, 0f, width, fling))
        assertEquals(0, HomePresentation.swipeDirection(-100f, 0f, width, fling))
        assertEquals(1, HomePresentation.swipeDirection(-60f, -2500f, width, fling))
        // A fling back toward the start cancels instead of switching the other way.
        assertEquals(0, HomePresentation.swipeDirection(-60f, 2500f, width, fling))
    }

    @Test
    fun swipeTargetStopsAtEnds() {
        assertEquals(1, HomePresentation.swipeTargetIndex(0, 3, 1))
        assertNull(HomePresentation.swipeTargetIndex(0, 3, -1))
        assertNull(HomePresentation.swipeTargetIndex(2, 3, 1))
        assertEquals(1, HomePresentation.swipeTargetIndex(2, 3, -1))
        assertNull(HomePresentation.swipeTargetIndex(-1, 3, 1))
    }

    @Test
    fun nowcastUsesActualTimesAndKeepsMissingAndZeroReadings() {
        val now = 1_700_000_023_456L
        val steps = listOf(
            RadarNowcastStep(now + 300_001, 2.0),
            RadarNowcastStep(now, 4.0),
            RadarNowcastStep(now + 1, null),
            RadarNowcastStep(now - 1, 1.0),
            RadarNowcastStep(now + 120_000, 0.0),
        )
        val bars = HomePresentation.nowcastBars(steps, now)
        assertEquals(listOf(1L, 2L, 6L), bars.map { it.minutes })
        assertEquals(listOf(null, 0.0, 2.0), bars.map { it.step.intensityLowerBoundMmPerHour })
        assertEquals(now + 1, HomePresentation.nextNowcastTick(bars))
        assertEquals(listOf(2L, 5L), HomePresentation.nowcastBars(steps, now + 1).map { it.minutes })
    }

    @Test
    fun minuteTicksRemoveExpiredStepsAndStopWhenEmpty() {
        val steps = (1..13).map { RadarNowcastStep(it * 300_000L, 0.1) }
        val bars = HomePresentation.nowcastBars(steps, 0)
        assertEquals((5L..60L step 5).toList(), bars.map { it.minutes })
        assertEquals(60_000L, HomePresentation.nextNowcastTick(bars))
        assertEquals(4L, HomePresentation.nowcastBars(steps, 60_000).first().minutes)
        assertEquals(steps[1], HomePresentation.nowcastBars(steps, 300_000).first().step)
        assertNull(HomePresentation.nextNowcastTick(HomePresentation.nowcastBars(steps, 3_900_000)))
    }
}
