package com.shortshunter.app.ui.components

import org.junit.Assert.assertEquals
import org.junit.Test

/** Pure helpers behind IntSliderRow, WeeklyBarChart and formatDuration. */
class ComponentLogicTest {

    // ---- IntSliderRow ----

    @Test
    fun snapToStep_roundsToNearestStopFromRangeStart() {
        assertEquals(100, snapToStep(104f, 10..1000, 10))
        assertEquals(110, snapToStep(106f, 10..1000, 10))
        assertEquals(10, snapToStep(10f, 10..1000, 10))
        assertEquals(3, snapToStep(3.4f, 0..10, 1))
    }

    @Test
    fun snapToStep_clampsToRange() {
        assertEquals(10, snapToStep(-50f, 10..1000, 10))
        assertEquals(1000, snapToStep(5000f, 10..1000, 10))
    }

    @Test
    fun snapToStep_unevenRangeNeverExceedsLast() {
        // 0..100 step 30 → stops 0, 30, 60, 90; 100 is 3.33 steps → 90.
        assertEquals(90, snapToStep(100f, 0..100, 30))
        // 0..100 step 40 → 100 is 2.5 steps → rounds to 3 (120) → clamped to 100.
        assertEquals(100, snapToStep(100f, 0..100, 40))
    }

    @Test
    fun sliderSteps_countsIntermediateStops() {
        assertEquals(98, sliderSteps(10..1000, 10)) // 100 stops = 2 ends + 98 between
        assertEquals(9, sliderSteps(0..10, 1))
        assertEquals(0, sliderSteps(0..10, 10))
        assertEquals(0, sliderSteps(0..10, 20))
    }

    // ---- WeeklyBarChart ----

    @Test
    fun barFractions_scaleToMax() {
        assertEquals(listOf(0.5f, 1f, 0f, 0.25f), barFractions(listOf(2f, 4f, 0f, 1f)))
    }

    @Test
    fun barFractions_allZeroIsFlatBaseline() {
        assertEquals(listOf(0f, 0f, 0f), barFractions(listOf(0f, 0f, 0f)))
        assertEquals(emptyList<Float>(), barFractions(emptyList()))
    }

    @Test
    fun barFractions_ignoresNegativeAndNonFinite() {
        assertEquals(
            listOf(0f, 1f, 0f, 0f),
            barFractions(listOf(-3f, 2f, Float.NaN, Float.POSITIVE_INFINITY)),
        )
    }

    // ---- formatDuration ----

    @Test
    fun durationParts_splitsHoursAndMinutes() {
        assertEquals(0 to 0, durationParts(0L))
        assertEquals(0 to 0, durationParts(59_999L))
        assertEquals(0 to 1, durationParts(60_000L))
        assertEquals(0 to 59, durationParts(59 * 60_000L + 59_999L))
        assertEquals(1 to 0, durationParts(60 * 60_000L))
        assertEquals(2 to 5, durationParts(125 * 60_000L))
    }

    @Test
    fun durationParts_negativeIsZero_andHoursCapped() {
        assertEquals(0 to 0, durationParts(-5_000L))
        assertEquals(Int.MAX_VALUE, durationParts(Long.MAX_VALUE).first)
    }
}
