package com.example.weather.ui

import java.time.Instant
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
    fun germanyTimeFollowsWinterAndSummerTime() {
        fun label(instant: String) = HomePresentation.germanyTimeLabel(Instant.parse(instant).toEpochMilli())
        assertEquals("ドイツ 14:05・12/23（水）", label("2026-12-23T13:05:00Z"))
        assertEquals("ドイツ 9:00・7/1（水）", label("2026-07-01T07:00:00Z"))
        // Japan is already on 12/24 (07:30) while Germany is still on 12/23.
        assertEquals("ドイツ 23:30・12/23（水）", label("2026-12-23T22:30:00Z"))
    }

    @Test
    fun clockTicksOnMinuteBoundaries() {
        assertEquals(60_000L, HomePresentation.millisToNextMinute(120_000L))
        assertEquals(1L, HomePresentation.millisToNextMinute(59_999L))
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
}
