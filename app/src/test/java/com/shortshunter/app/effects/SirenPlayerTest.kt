package com.shortshunter.app.effects

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

/**
 * M19 FS1 (D15): the pure loop speed/pitch curve behind [SirenPlayer.progress]. FIX7 FM1: the random loop start cue
 * behind [SirenPlayer.start]. MediaPlayer / resource wiring: by review.
 */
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

    /** A [Random] whose `nextInt(until)` returns [pick] (`until` → value) and records each `until`. */
    private class FakeRandom(private val pick: (Int) -> Int) : Random() {
        val untils = mutableListOf<Int>()
        override fun nextBits(bitCount: Int): Int = 0
        override fun nextInt(until: Int): Int = pick(until).also { untils += until }
    }

    @Test
    fun offset_isZeroForAtMostOneCueOrUnknownDuration() {
        val never = FakeRandom { error("no draw expected for $it") }
        for (d in listOf(0, 1, 4999, 5000, 9999, -1, Int.MIN_VALUE)) {
            assertEquals("duration=$d", 0, sirenStartOffsetMs(d, never))
        }
        assertTrue(never.untils.isEmpty())
    }

    @Test
    fun offset_twoCues_isZeroOr5000() {
        val seen = (0 until 200).map { sirenStartOffsetMs(10000, Random(it)) }.toSet()
        assertEquals(setOf(0, 5000), seen)
    }

    @Test
    fun offset_medley_isACueMultipleAndReachesAllTwelveCues() {
        val rnd = Random(7)
        val seen = mutableSetOf<Int>()
        repeat(2000) {
            val ms = sirenStartOffsetMs(60000, rnd)
            assertTrue("ms=$ms", ms % SIREN_CUE_MS == 0 && ms in 0..55000)
            seen += ms
        }
        assertEquals((0..11).map { it * SIREN_CUE_MS }.toSet(), seen)
    }

    @Test
    fun offset_partialLastSlotIsNeverAStart() {
        val rnd = Random(11)
        val max = (0 until 2000).maxOf { sirenStartOffsetMs(59999, rnd) }
        assertEquals(50000, max)
    }

    @Test
    fun offset_drawsFromCueCount_lastAndFirstCue() {
        val last = FakeRandom { it - 1 }
        assertEquals(55000, sirenStartOffsetMs(60000, last))
        assertEquals(listOf(12), last.untils)
        assertEquals(0, sirenStartOffsetMs(60000, FakeRandom { 0 }))
    }
}
