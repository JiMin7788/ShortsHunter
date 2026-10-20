package com.shortshunter.app.stats

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class StatsMathTest {

    private val today = 20_000L

    private fun clean(offset: Int, sessions: Int = 1) = DailyStats(today - offset, sessions = sessions)
    private fun siren(offset: Int) = DailyStats(today - offset, sessions = 1, sirens = 1)
    private fun emergency(offset: Int) = DailyStats(today - offset, emergencyUnlocks = 1)

    // ---- DailyStats.plus ----

    @Test
    fun plus_addsEveryCounter_keepsDay() {
        val row = DailyStats(today, 1, 2, 3, 4, 5, 6L)
        val sum = row + StatsDelta(today - 3, 10, 20, 30, 40, 50, 60L)
        assertEquals(DailyStats(today, 11, 22, 33, 44, 55, 66L), sum)
    }

    // ---- AC3: apply / lastNDays ----

    @Test
    fun ac3_apply_mergesByDay() {
        val days = listOf(DailyStats(today - 1, sessions = 1, watchMs = 100L))
        val deltas = listOf(
            StatsDelta(today, sirens = 1),
            StatsDelta(today - 1, sessions = 2, watchMs = 50L),
            StatsDelta(today, stepsWalked = 3),
        )
        assertEquals(
            listOf(
                DailyStats(today - 1, sessions = 3, watchMs = 150L),
                DailyStats(today, sirens = 1, stepsWalked = 3),
            ),
            StatsMath.apply(days, deltas, today),
        )
    }

    @Test
    fun ac3_apply_keepsAscendingOrder() {
        val days = listOf(clean(2), clean(10), clean(5))
        val deltas = listOf(StatsDelta(today, sessions = 1), StatsDelta(today - 7, sessions = 1))
        val result = StatsMath.apply(days, deltas, today)
        assertEquals(listOf(today - 10, today - 7, today - 5, today - 2, today), result.map { it.epochDay })
    }

    @Test
    fun ac3_apply_prunesOlderThan90Days() {
        val days = listOf(clean(90), clean(89), clean(0))
        val result = StatsMath.apply(days, listOf(StatsDelta(today - 95, sessions = 1)), today)
        assertEquals(listOf(today - 89, today), result.map { it.epochDay })

        val full = (0 until 120).map { clean(it) }
        val pruned = StatsMath.apply(full, emptyList(), today)
        assertEquals(StatsMath.KEEP_DAYS, pruned.size)
        assertEquals(today - StatsMath.KEEP_DAYS + 1, pruned.first().epochDay)
        assertEquals(today, pruned.last().epochDay)
    }

    @Test
    fun ac3_apply_dropsRowsAfterToday() {
        val result = StatsMath.apply(listOf(clean(-1)), listOf(StatsDelta(today + 2, sessions = 1)), today)
        assertEquals(emptyList<DailyStats>(), result)
    }

    @Test
    fun ac3_apply_sumsDuplicateRows() {
        val result = StatsMath.apply(listOf(clean(1, sessions = 2), clean(1, sessions = 3)), emptyList(), today)
        assertEquals(listOf(DailyStats(today - 1, sessions = 5)), result)
    }

    @Test
    fun ac3_lastNDays_fillsGapsWithZeroRows() {
        val days = listOf(clean(5, sessions = 1), clean(1, sessions = 2), clean(30, sessions = 9))
        val week = StatsMath.lastNDays(days, today, 7)
        assertEquals((today - 6..today).toList(), week.map { it.epochDay })
        assertEquals(DailyStats(today - 5, sessions = 1), week[1])
        assertEquals(DailyStats(today - 1, sessions = 2), week[5])
        assertEquals(DailyStats(today), week[6])
        assertEquals(DailyStats(today - 6), week[0])
        assertEquals(3, week.sumOf { it.sessions }) // the today-30 row is outside the window
    }

    @Test
    fun ac3_lastNDays_nonPositiveIsEmpty() {
        assertEquals(emptyList<DailyStats>(), StatsMath.lastNDays(listOf(clean(0)), today, 0))
        assertEquals(emptyList<DailyStats>(), StatsMath.lastNDays(listOf(clean(0)), today, -3))
    }

    // ---- AC4: streaks ----

    @Test
    fun ac4_isClean() {
        assertTrue(StatsMath.isClean(DailyStats(today, sessions = 5, resisted = 2, stepsWalked = 9, watchMs = 1L)))
        assertFalse(StatsMath.isClean(siren(0)))
        assertFalse(StatsMath.isClean(emergency(0)))
    }

    @Test
    fun ac4_cleanTodayPlusTwoCleanDays_is3() {
        val days = listOf(siren(3), clean(2), clean(1), clean(0))
        assertEquals(3, StatsMath.currentStreak(days, today, firstEpochDay = today - 10))
    }

    @Test
    fun ac4_todayNotClean_is0() {
        assertEquals(0, StatsMath.currentStreak(listOf(clean(1), siren(0)), today, today - 10))
        assertEquals(0, StatsMath.currentStreak(listOf(clean(1), emergency(0)), today, today - 10))
    }

    @Test
    fun ac4_missingRowsAreClean() {
        assertEquals(5, StatsMath.currentStreak(listOf(siren(5)), today, firstEpochDay = today - 30))
        assertEquals(31, StatsMath.currentStreak(emptyList(), today, firstEpochDay = today - 30))
    }

    @Test
    fun ac4_daysBeforeFirstDayDontCount() {
        assertEquals(3, StatsMath.currentStreak(emptyList(), today, firstEpochDay = today - 2))
        assertEquals(3, StatsMath.bestStreak(listOf(siren(5)), today, firstEpochDay = today - 2))
        assertEquals(1, StatsMath.currentStreak(emptyList(), today, firstEpochDay = today))
        // Clock moved before the first day: nothing counts.
        assertEquals(0, StatsMath.currentStreak(emptyList(), today, firstEpochDay = today + 1))
        assertEquals(0, StatsMath.bestStreak(emptyList(), today, firstEpochDay = today + 1))
    }

    @Test
    fun ac4_bestStreak_twoRuns_returnsLonger() {
        // first = today-20; sirens on today-10 and today-3 → runs 10 (today-20..today-11), 6, 3 (current).
        val days = listOf(siren(10), siren(3), clean(1))
        assertEquals(10, StatsMath.bestStreak(days, today, firstEpochDay = today - 20))
        assertEquals(3, StatsMath.currentStreak(days, today, firstEpochDay = today - 20))
        // Longer run is the current one.
        val recent = listOf(emergency(15))
        assertEquals(15, StatsMath.bestStreak(recent, today, firstEpochDay = today - 20))
    }

    @Test
    fun ac4_bestStreak_allDirty_is0() {
        val days = listOf(siren(2), siren(1), siren(0))
        assertEquals(0, StatsMath.bestStreak(days, today, firstEpochDay = today - 2))
    }

    @Test
    fun ac4_streaksLimitedToKeptWindow() {
        // A siren day older than KEEP_DAYS is pruned, so days before the window never count.
        assertEquals(StatsMath.KEEP_DAYS, StatsMath.currentStreak(emptyList(), today, firstEpochDay = today - 200))
        assertEquals(StatsMath.KEEP_DAYS, StatsMath.bestStreak(emptyList(), today, firstEpochDay = today - 200))
    }

    // ---- totals ----

    @Test
    fun totals_sumsEveryCounter() {
        val days = listOf(DailyStats(today - 1, 1, 2, 3, 4, 5, 6L), DailyStats(today, 10, 20, 30, 40, 50, 60L))
        assertEquals(DailyStats(-1, 11, 22, 33, 44, 55, 66L), StatsMath.totals(days))
        assertEquals(DailyStats(-1), StatsMath.totals(emptyList()))
    }

    // ---- AC5: encode / decode ----

    @Test
    fun ac5_roundTrip() {
        val days = listOf(DailyStats(today - 1, 1, 2, 3, 4, 5, 6_000_000_000L), DailyStats(today, 0, 0, 0, 0, 0, 0L))
        assertEquals(days, StatsMath.decode(StatsMath.encode(days)))
        assertEquals(emptyList<DailyStats>(), StatsMath.decode(StatsMath.encode(emptyList())))
    }

    @Test
    fun ac5_malformedTokensSkipped() {
        val raw = listOf(
            "20000,1,0,0,0,0,100",
            "garbage",
            "20001,1,2",
            "20002,a,0,0,0,0,5",
            "20003,1,0,0,0,0,-5",
            "20004,-1,0,0,0,0,5",
            "20005,1,0,0,0,0,5,9",
            "",
            " 20006 , 1 ,0,0,2,0, 7 ",
        ).joinToString(";")
        assertEquals(
            listOf(
                DailyStats(20_000L, sessions = 1, watchMs = 100L),
                DailyStats(20_006L, sessions = 1, stepsWalked = 2, watchMs = 7L),
            ),
            StatsMath.decode(raw),
        )
    }

    @Test
    fun ac5_nullOrBlankIsEmpty() {
        assertEquals(emptyList<DailyStats>(), StatsMath.decode(null))
        assertEquals(emptyList<DailyStats>(), StatsMath.decode(""))
        assertEquals(emptyList<DailyStats>(), StatsMath.decode("   "))
    }
}
