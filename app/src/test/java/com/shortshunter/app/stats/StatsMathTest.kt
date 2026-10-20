package com.shortshunter.app.stats

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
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
    fun ac3_apply_keepsRowsUpToTwoDaysAhead() {
        // Local date moved back (westward zone change / clock): tomorrow's counters must survive.
        val tomorrow = DailyStats(today + 1, sessions = 5, sirens = 1)
        val result = StatsMath.apply(
            listOf(tomorrow, clean(0)),
            listOf(StatsDelta(today + 2, sessions = 1), StatsDelta(today + 3, sessions = 1)),
            today,
        )
        assertEquals(listOf(DailyStats(today, sessions = 1), tomorrow, DailyStats(today + 2, sessions = 1)), result)
        assertEquals(today + StatsMath.MAX_FUTURE_DAYS, result.last().epochDay) // today+3 is dropped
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
    fun ac4_threeArgOverloads_missingRowsCleanBackToFirstDay() {
        // Without persisted values every day without a row since the first day is clean (exact without pruning).
        assertEquals(201, StatsMath.currentStreak(emptyList(), today, firstEpochDay = today - 200))
        assertEquals(201, StatsMath.bestStreak(emptyList(), today, firstEpochDay = today - 200))
        assertEquals(195, StatsMath.bestStreak(listOf(siren(5)), today, firstEpochDay = today - 200))
    }

    // ---- AC4 amendment (Lead Q2): exact streaks beyond the 90-day window ----

    /** Only clean rows inside the kept window, as `apply` leaves them during a long streak. */
    private val cleanWindow = listOf(clean(89), clean(45), clean(0))

    @Test
    fun ac4_streak120Days_lastUncleanNull() {
        val first = today - 119 // today is the 120th day; nothing unclean ever
        assertEquals(120, StatsMath.currentStreak(cleanWindow, today, first, lastUncleanEpochDay = null))
        assertEquals(120, StatsMath.bestStreak(cleanWindow, today, first, null, bestStreakEver = 0))
    }

    @Test
    fun ac4_streak120Days_lastUncleanOlderThanWindow() {
        val first = today - 300
        val unclean = today - 120 // its row was pruned long ago; only the persisted value remembers it
        assertEquals(120, StatsMath.currentStreak(cleanWindow, today, first, unclean))
        assertEquals(120, StatsMath.bestStreak(cleanWindow, today, first, unclean, bestStreakEver = 0))
        assertTrue(StatsMath.bestStreak(cleanWindow, today, first, unclean, bestStreakEver = 50) >= 120)
        assertEquals(150, StatsMath.bestStreak(cleanWindow, today, first, unclean, bestStreakEver = 150))
        // The 3-arg overload cannot see the pruned siren.
        assertEquals(301, StatsMath.currentStreak(cleanWindow, today, first))
    }

    @Test
    fun ac4_lastUncleanInsideWindow() {
        val first = today - 300
        // The persisted value alone (no row) stops the streak.
        assertEquals(10, StatsMath.currentStreak(emptyList(), today, first, lastUncleanEpochDay = today - 10))
        // A later unclean row wins over an older persisted value.
        assertEquals(5, StatsMath.currentStreak(listOf(siren(5)), today, first, lastUncleanEpochDay = today - 10))
        // Window runs: today-89..today-11 (79), today-9..today-6 (4), today-4..today (5).
        assertEquals(79, StatsMath.bestStreak(listOf(siren(5)), today, first, today - 10, bestStreakEver = 0))
    }

    @Test
    fun ac4_lastUncleanNull_rowsDecide() {
        assertEquals(20, StatsMath.currentStreak(listOf(siren(20)), today, today - 300, lastUncleanEpochDay = null))
        assertEquals(0, StatsMath.currentStreak(listOf(emergency(0)), today, today - 300, lastUncleanEpochDay = null))
    }

    @Test
    fun ac4_lastUncleanToday_is0() {
        assertEquals(0, StatsMath.currentStreak(emptyList(), today, today - 300, lastUncleanEpochDay = today))
    }

    @Test
    fun ac4_uncleanAfterToday_is0() {
        // Local date moved back after an unclean day: unclean on or after today → no streak.
        assertEquals(0, StatsMath.currentStreak(emptyList(), today, today - 300, lastUncleanEpochDay = today + 1))
        assertEquals(0, StatsMath.currentStreak(listOf(siren(4)), today, today - 300, today + 2))
        // Reviewer probe: siren row on today+1, older unclean pruned, first day 300 days ago.
        val days = cleanWindow + siren(-1)
        assertEquals(0, StatsMath.currentStreak(days, today, today - 300, lastUncleanEpochDay = today + 1))
        // An unclean row after today counts the same without a persisted value.
        assertEquals(0, StatsMath.currentStreak(days, today, today - 300, lastUncleanEpochDay = null))
        assertEquals(0, StatsMath.currentStreak(days, today, firstEpochDay = today - 300))
    }

    @Test
    fun ac4_bestStreakOverload_neverBelowCurrent_respectsFirstDay() {
        val first = today - 300
        assertEquals(200, StatsMath.currentStreak(cleanWindow, today, first, today - 200))
        assertEquals(200, StatsMath.bestStreak(cleanWindow, today, first, today - 200, bestStreakEver = 120))
        assertEquals(3, StatsMath.bestStreak(emptyList(), today, today - 2, null, 0))
        assertEquals(0, StatsMath.bestStreak(emptyList(), today, today + 1, null, 0))
    }

    @Test
    fun latestUnclean_latestDayUpToToday() {
        assertNull(StatsMath.latestUnclean(null, listOf(clean(0), clean(3)), today))
        assertEquals(today - 2, StatsMath.latestUnclean(null, listOf(siren(7), emergency(2), clean(0)), today))
        assertEquals(today - 1, StatsMath.latestUnclean(today - 1, listOf(siren(7)), today))
        assertEquals(today - 7, StatsMath.latestUnclean(today - 200, listOf(siren(7)), today))
        // Rows after today (wrong clock) are ignored.
        assertEquals(today - 7, StatsMath.latestUnclean(null, listOf(siren(7), siren(-2)), today))
    }

    @Test
    fun bestStreakAfter_firstSirenToday_keepsStreakThatEndedYesterday() {
        val first = today - 300
        val after = cleanWindow.filter { it.epochDay != today } + siren(0)
        // 120 clean days (today-120..today-1) end with today's first siren.
        assertEquals(120, StatsMath.bestStreakAfter(0, cleanWindow, today - 121, after, today, today, first))
    }

    @Test
    fun bestStreakAfter_secondSirenToday_doesNotRecountOlderHistory() {
        // Today already unclean; the older unclean day (today-121) was pruned. The streak until yesterday was taken
        // at the first siren, so it must not be recomputed here (it would credit time before the window).
        val before = listOf(clean(45), siren(0))
        val after = listOf(clean(45), DailyStats(today, sessions = 2, sirens = 2))
        assertEquals(50, StatsMath.bestStreakAfter(50, before, today, after, today, today, today - 300))
    }

    @Test
    fun brokenClockUnclean_clampedToToday_doesNotFreezeStreak() {
        val first = today - 300
        // Up to MAX_FUTURE_DAYS ahead is a plausible zone/clock move back: kept, streak 0.
        assertEquals(today + 2, StatsMath.latestUnclean(today + 2, cleanWindow, today))
        assertEquals(0, StatsMath.currentStreak(cleanWindow, today, first, today + 2))
        // Further ahead = broken clock (set a year ahead once): clamped to today.
        assertEquals(today, StatsMath.latestUnclean(today + 3, cleanWindow, today))
        assertEquals(today, StatsMath.latestUnclean(today + 400, cleanWindow, today))
        assertEquals(0, StatsMath.currentStreak(cleanWindow, today, first, today + 400)) // today counts as unclean
        // The repository keeps the clamped value, so the streak resumes the next day instead of in a year.
        val kept = StatsMath.latestUnclean(today + 400, cleanWindow, today)
        assertEquals(1, StatsMath.currentStreak(cleanWindow, today + 1, first, kept))
        val keptLater = StatsMath.latestUnclean(kept, cleanWindow, today + 2)
        assertEquals(2, StatsMath.currentStreak(cleanWindow, today + 2, first, keptLater))
        // bestStreakAfter is not frozen either: the streak until yesterday is still taken.
        assertEquals(30, StatsMath.bestStreakAfter(0, cleanWindow, today - 31, cleanWindow, today + 400, today, first))
        // Unclean rows beyond MAX_FUTURE_DAYS (broken clock) do not zero the streak.
        assertEquals(301, StatsMath.currentStreak(cleanWindow + siren(-3), today, first, null))
    }

    @Test
    fun bestStreakAfter_uncleanAfterToday_doesNotRaiseBest() {
        val first = today - 300
        // Date moved back after a siren recorded on today+1; a clean add today must not credit anything.
        val before = cleanWindow + siren(-1)
        val after = before.map { if (it.epochDay == today) it.copy(sessions = it.sessions + 1) else it }
        assertEquals(10, StatsMath.bestStreakAfter(10, before, today + 1, after, today + 1, today, first))
        assertEquals(0, StatsMath.bestStreakAfter(0, before, today + 1, after, today + 1, today, first))
        // Even when the before-state alone would suggest a 14-day streak until yesterday.
        assertEquals(10, StatsMath.bestStreakAfter(10, cleanWindow, today - 15, cleanWindow, today + 1, today, first))
    }

    @Test
    fun bestStreakAfter_cleanChange_takesCurrentStreak_keepsLargerBest() {
        val first = today - 300
        assertEquals(15, StatsMath.bestStreakAfter(10, cleanWindow, today - 15, cleanWindow, today - 15, today, first))
        assertEquals(40, StatsMath.bestStreakAfter(40, cleanWindow, today - 15, cleanWindow, today - 15, today, first))
        // Before the first day nothing counts.
        assertEquals(0, StatsMath.bestStreakAfter(0, emptyList(), null, emptyList(), null, today, today + 1))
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
