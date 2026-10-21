package com.shortshunter.app.effects

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** M19 FS1 (D15): the pure loop speed/pitch curve behind [SirenPlayer.progress]. MediaPlayer wiring: by review. */
class SirenPlayerTest {

    private val eps = 1e-5f

    @Test
    fun speed_isOneBeforeAnyStep_andMinimumWhenAllWalked() {
        assertEquals(1f, sirenPlaybackSpeed(100, 100), eps)
        assertEquals(0.62f, sirenPlaybackSpeed(0, 100), eps)
        assertEquals(SIREN_MIN_SPEED, sirenPlaybackSpeed(0, 1), eps)
    }

    @Test
    fun speed_fallsLinearlyWithWalkedFraction() {
        assertEquals(1f - 0.38f * 0.5f, sirenPlaybackSpeed(50, 100), eps)
        assertEquals(1f - 0.38f * 0.25f, sirenPlaybackSpeed(75, 100), eps)
        assertEquals(1f - 0.38f / 3f, sirenPlaybackSpeed(2, 3), eps)
        assertEquals(1f - 0.38f * 2f / 3f, sirenPlaybackSpeed(1, 3), eps)
    }

    @Test
    fun speed_isMonotonicAndBoundedOverAWholeWalk() {
        var last = 1f
        for (rem in 1000 downTo 0) {
            val v = sirenPlaybackSpeed(rem, 1000)
            assertTrue("rem=$rem", v <= last && v >= SIREN_MIN_SPEED && v <= 1f)
            last = v
        }
    }

    @Test
    fun speed_clampsOutOfRangeInputs() {
        assertEquals(1f, sirenPlaybackSpeed(5, 0), eps) // no total -> unchanged
        assertEquals(1f, sirenPlaybackSpeed(0, -3), eps)
        assertEquals(1f, sirenPlaybackSpeed(150, 100), eps) // more left than total -> nothing walked
        assertEquals(SIREN_MIN_SPEED, sirenPlaybackSpeed(-5, 100), eps) // overshoot -> fully walked
        assertEquals(SIREN_MIN_SPEED, sirenPlaybackSpeed(Int.MIN_VALUE, Int.MAX_VALUE), eps) // no overflow
        assertEquals(1f, sirenPlaybackSpeed(Int.MAX_VALUE, Int.MAX_VALUE), eps)
    }
}
