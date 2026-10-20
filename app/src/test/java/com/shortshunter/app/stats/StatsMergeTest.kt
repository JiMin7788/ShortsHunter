package com.shortshunter.app.stats

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** FIX1 A13: the merge steps of [StatsRepository], extracted into the pure [StatsMerge]. */
class StatsMergeTest {

    private val today = 20_000L
    private val nothing = StatsValues(emptyList(), firstEpochDay = null, lastUncleanEpochDay = null, bestStreakEver = 0)

    // ---- onLoad: stored values + deltas added before the load finished ----

    @Test
    fun onLoad_firstRun_firstDayIsToday_earlyDeltasKept() {
        val v = StatsMerge.onLoad(nothing, listOf(StatsDelta(today, sessions = 1, watchMs = 5_000L)), today)
        assertEquals(listOf(DailyStats(today, sessions = 1, watchMs = 5_000L)), v.days)
        assertEquals(today, v.firstEpochDay)
        assertNull(v.lastUncleanEpochDay)
        assertEquals(1, v.bestStreakEver) // today is clean so far
    }

    @Test
    fun onLoad_storedRowsAndEarlyDeltas_summedPerDay_derivedValuesKept() {
        val stored = StatsValues(
            days = listOf(DailyStats(today - 1, watchMs = 1_000L), DailyStats(today, sessions = 2, watchMs = 3_000L)),
            firstEpochDay = today - 5,
            lastUncleanEpochDay = today - 3,
            bestStreakEver = 4,
        )
        val v = StatsMerge.onLoad(stored, listOf(StatsDelta(today, sessions = 1, watchMs = 500L)), today)
        assertEquals(
            listOf(DailyStats(today - 1, watchMs = 1_000L), DailyStats(today, sessions = 3, watchMs = 3_500L)),
            v.days,
        )
        assertEquals(today - 5, v.firstEpochDay)
        assertEquals(today - 3, v.lastUncleanEpochDay)
        assertEquals(4, v.bestStreakEver) // stored best (4) > current streak (3)
    }

    @Test
    fun onLoad_storedFirstDayAfterToday_movesBackToToday() {
        val v = StatsMerge.onLoad(nothing.copy(firstEpochDay = today + 3), emptyList(), today)
        assertEquals(today, v.firstEpochDay)
    }

    // ---- applyDeltas: add() ----

    @Test
    fun applyDeltas_beforeLoad_rowsAndUncleanUpdated_bestLeftForTheLoad() {
        val v = StatsMerge.applyDeltas(nothing, listOf(StatsDelta(today, sirens = 1)), today)
        assertEquals(listOf(DailyStats(today, sirens = 1)), v.days)
        assertNull(v.firstEpochDay)
        assertEquals(today, v.lastUncleanEpochDay)
        assertEquals(0, v.bestStreakEver)
    }

    @Test
    fun applyDeltas_firstSirenToday_endsTheStreak_bestKeepsItsLength() {
        val base = StatsValues(emptyList(), firstEpochDay = today - 10, lastUncleanEpochDay = null, bestStreakEver = 3)
        val v = StatsMerge.applyDeltas(base, listOf(StatsDelta(today, sirens = 1)), today)
        assertEquals(today, v.lastUncleanEpochDay)
        assertEquals(10, v.bestStreakEver) // the 10 clean days until yesterday
        assertEquals(0, StatsMath.currentStreak(v.days, today, today - 10, v.lastUncleanEpochDay))
    }

    // ---- toDisk: one write, never a blind overwrite ----

    @Test
    fun toDisk_diskRowsPlusBatch_firstMin_uncleanMax_bestMax() {
        val disk = StatsValues(
            days = listOf(DailyStats(today, sessions = 1, watchMs = 1_000L)),
            firstEpochDay = today - 2,
            lastUncleanEpochDay = today - 1,
            bestStreakEver = 5,
        )
        val memory = StatsValues(
            days = listOf(DailyStats(today, sessions = 9, watchMs = 9_999L)), // not written as such
            firstEpochDay = today - 1,
            lastUncleanEpochDay = today - 4,
            bestStreakEver = 3,
        )
        val v = StatsMerge.toDisk(disk, memory, listOf(StatsDelta(today, sessions = 1, watchMs = 500L)), today)
        assertEquals(listOf(DailyStats(today, sessions = 2, watchMs = 1_500L)), v.days)
        assertEquals(today - 2, v.firstEpochDay)
        assertEquals(today - 1, v.lastUncleanEpochDay)
        assertEquals(5, v.bestStreakEver)
    }

    @Test
    fun toDisk_emptyBatch_diskRowsUntouched_furtherAlongMemoryValuesWin() {
        val disk = StatsValues(listOf(DailyStats(today - 1, watchMs = 7L)), null, null, 0)
        val memory = StatsValues(listOf(DailyStats(today, watchMs = 99L)), today - 3, today, 2)
        val v = StatsMerge.toDisk(disk, memory, emptyList(), today)
        assertEquals(disk.days, v.days)
        assertEquals(today - 3, v.firstEpochDay)
        assertEquals(today, v.lastUncleanEpochDay)
        assertEquals(2, v.bestStreakEver)
    }

    @Test
    fun toDisk_brokenClockUncleanDay_clampedToToday_plausibleFutureKept() {
        val broken = StatsMerge.toDisk(nothing.copy(lastUncleanEpochDay = today + 400), nothing, emptyList(), today)
        assertEquals(today, broken.lastUncleanEpochDay)
        val ahead = today + StatsMath.MAX_FUTURE_DAYS
        val plausible = StatsMerge.toDisk(nothing.copy(lastUncleanEpochDay = ahead), nothing, emptyList(), today)
        assertEquals(ahead, plausible.lastUncleanEpochDay)
    }

    // ---- afterWrite: memory re-synced from what was written ----

    @Test
    fun afterWrite_afterFailedInitialRead_bringsStoredHistoryBack_keepsDeltasAddedDuringTheEdit() {
        // The initial read failed: memory started empty and only knows this session.
        val memory = StatsValues(listOf(DailyStats(today, sessions = 1)), today, null, 1)
        val saved = StatsValues(
            days = listOf(DailyStats(today - 30, sirens = 1), DailyStats(today, sessions = 1)),
            firstEpochDay = today - 60,
            lastUncleanEpochDay = today - 30,
            bestStreakEver = 20,
        )
        val v = StatsMerge.afterWrite(memory, saved, listOf(StatsDelta(today, sessions = 1)), today)
        assertEquals(listOf(DailyStats(today - 30, sirens = 1), DailyStats(today, sessions = 2)), v.days)
        assertEquals(today - 60, v.firstEpochDay)
        assertEquals(today - 30, v.lastUncleanEpochDay)
        assertEquals(20, v.bestStreakEver)
    }

    @Test
    fun loadAddWrite_memoryStaysDiskPlusPending_noDoubleCounting() {
        val disk0 = StatsValues(listOf(DailyStats(today - 1, watchMs = 10L)), today - 5, null, 0)
        val loaded = StatsMerge.onLoad(disk0, emptyList(), today)
        val batch = listOf(StatsDelta(today, sessions = 1, watchMs = 20L))
        val afterAdd = StatsMerge.applyDeltas(loaded, batch, today)
        val disk1 = StatsMerge.toDisk(disk0, afterAdd, batch, today)
        assertEquals(afterAdd.days, disk1.days)
        val resynced = StatsMerge.afterWrite(afterAdd, disk1, emptyList(), today)
        assertEquals(afterAdd, resynced)
        // A second write of the same memory with an empty batch changes nothing on disk.
        assertEquals(disk1, StatsMerge.toDisk(disk1, resynced, emptyList(), today))
    }
}
