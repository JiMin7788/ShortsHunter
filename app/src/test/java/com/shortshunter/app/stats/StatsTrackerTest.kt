package com.shortshunter.app.stats

import com.shortshunter.app.alert.AlertConfig
import com.shortshunter.app.alert.AlertEnv
import com.shortshunter.app.alert.AlertEvent
import com.shortshunter.app.alert.AlertEvent.AllowanceElapsed
import com.shortshunter.app.alert.AlertEvent.CallStarted
import com.shortshunter.app.alert.AlertEvent.EmergencyUnlock
import com.shortshunter.app.alert.AlertEvent.ScreenOff
import com.shortshunter.app.alert.AlertEvent.ShortsGone
import com.shortshunter.app.alert.AlertEvent.ShortsVisible
import com.shortshunter.app.alert.AlertEvent.Step
import com.shortshunter.app.alert.AlertEvent.WarningElapsed
import com.shortshunter.app.alert.AlertSnapshot
import com.shortshunter.app.alert.AlertState
import com.shortshunter.app.alert.AlertStateMachine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.ZonedDateTime

class StatsTrackerTest {

    private val seoul = ZoneId.of("Asia/Seoul")
    private val cfg = AlertConfig(warningDelayMs = 3_000L, unlockSteps = 3, emergencyDailyLimit = 3)

    /** Epoch ms of 2026-10-[d] h:mi:s in Seoul. */
    private fun ms(d: Int, h: Int, mi: Int, s: Int = 0): Long =
        ZonedDateTime.of(2026, 10, d, h, mi, s, 0, seoul).toInstant().toEpochMilli()

    private fun day(d: Int): Long = LocalDate.of(2026, 10, d).toEpochDay()

    /** Feeds events through the real [AlertStateMachine.reduce] and the tracker, the way AlertController does. */
    private inner class Run(private val c: AlertConfig = cfg, zone: ZoneId = seoul) {
        val tracker = StatsTracker { zone }
        var snap = AlertSnapshot()
        val deltas = mutableListOf<StatsDelta>()
        var emergencyUsed = 0
        var stepsAvailable = true
        var inSleepWindow = false
        var inCall = false
        var allowanceLeftMs = 0L

        fun send(e: AlertEvent, nowMs: Long): AlertSnapshot {
            val env = AlertEnv(nowMs, inSleepWindow, inCall, emergencyUsed, stepsAvailable, allowanceLeftMs)
            val t = AlertStateMachine.reduce(snap, e, env, c)
            deltas += tracker.onTransition(snap, e, t.snapshot, nowMs)
            snap = t.snapshot
            return snap
        }

        fun flush(nowMs: Long): List<StatsDelta> = tracker.flush(nowMs).also { deltas += it }

        /** Sum of all recorded deltas for 2026-10-[d]. */
        fun on(d: Int): DailyStats =
            deltas.filter { it.epochDay == day(d) }.fold(DailyStats(day(d))) { acc, x -> acc + x }
    }

    // ---- AC1: recording rules from real reducer transitions ----

    @Test
    fun ac1_warningThenLeave_countsResisted() {
        val r = Run()
        val t0 = ms(21, 10, 0)
        assertTrue(r.send(ShortsVisible, t0).state is AlertState.Warning)
        assertEquals(AlertState.Idle, r.send(ShortsGone, t0 + 2_000).state)
        assertEquals(DailyStats(day(21), sessions = 1, resisted = 1, watchMs = 2_000), r.on(21))
    }

    @Test
    fun ac1_warningThenSiren_countsSiren() {
        val r = Run()
        val t0 = ms(21, 10, 0)
        r.send(ShortsVisible, t0)
        assertEquals(AlertState.Siren(3), r.send(WarningElapsed, t0 + 3_000).state)
        // Watch period still open: no watchMs yet.
        assertEquals(DailyStats(day(21), sessions = 1, sirens = 1), r.on(21))
    }

    @Test
    fun ac1_threeSteps_countStepsWalked() {
        val r = Run()
        val t0 = ms(21, 10, 0)
        r.send(ShortsVisible, t0)
        r.send(WarningElapsed, t0 + 3_000)
        r.send(ShortsGone, t0 + 5_000) // D1: siren continues after leaving
        r.send(Step, t0 + 6_000)
        r.send(Step, t0 + 7_000)
        assertEquals(AlertState.Idle, r.send(Step, t0 + 8_000).state)
        r.send(Step, t0 + 9_000) // stray step while Idle: not counted
        assertEquals(DailyStats(day(21), sessions = 1, sirens = 1, stepsWalked = 3, watchMs = 5_000), r.on(21))
    }

    @Test
    fun ac1_stepsOutsideSiren_notCounted() {
        val r = Run()
        val t0 = ms(21, 10, 0)
        r.send(Step, t0) // Idle
        r.send(ShortsVisible, t0 + 1_000)
        r.send(Step, t0 + 2_000) // Warning
        assertEquals(DailyStats(day(21), sessions = 1), r.on(21))
    }

    @Test
    fun ac1_emergencyUnlock_countsOne() {
        val r = Run()
        val t0 = ms(21, 10, 0)
        r.send(ShortsVisible, t0)
        r.send(WarningElapsed, t0 + 3_000)
        r.send(Step, t0 + 4_000)
        assertEquals(AlertState.Idle, r.send(EmergencyUnlock, t0 + 5_000).state)
        assertEquals(DailyStats(day(21), sessions = 1, sirens = 1, stepsWalked = 1, emergencyUnlocks = 1), r.on(21))
    }

    @Test
    fun ac1_rejectedEmergency_notCounted() {
        val r = Run().apply { emergencyUsed = 3 }
        val t0 = ms(21, 10, 0)
        r.send(ShortsVisible, t0)
        r.send(WarningElapsed, t0 + 3_000)
        assertEquals(AlertState.Siren(3), r.send(EmergencyUnlock, t0 + 5_000).state)
        assertEquals(0, r.on(21).emergencyUnlocks)
    }

    @Test
    fun ac1_strictRedetect_sirenWithoutWarning_andNewSirenAfterStepsCounted() {
        val r = Run()
        val t0 = ms(21, 10, 0)
        r.send(ShortsVisible, t0)
        r.send(WarningElapsed, t0 + 3_000)
        r.send(EmergencyUnlock, t0 + 10_000) // strict for 30 min, re-arm required
        r.emergencyUsed = 1
        r.send(ShortsGone, t0 + 20_000)
        // Strict mode: detection goes straight to the siren, no warning, nothing resisted.
        assertEquals(AlertState.Siren(3), r.send(ShortsVisible, t0 + 60_000).state)
        assertEquals(
            DailyStats(day(21), sessions = 2, sirens = 2, emergencyUnlocks = 1, watchMs = 20_000),
            r.on(21),
        )
        // Walking it off while still watching re-detects (D3); strict → a new siren in the same transition.
        r.send(Step, t0 + 70_000)
        r.send(Step, t0 + 71_000)
        assertEquals(AlertState.Siren(3), r.send(Step, t0 + 72_000).state)
        assertEquals(3, r.on(21).sirens)
        assertEquals(3, r.on(21).stepsWalked)
        assertEquals(0, r.on(21).resisted)
    }

    @Test
    fun ac1_redetectAfterSteps_withWarning_countsSirenOnNextEntryOnly() {
        val r = Run()
        val t0 = ms(21, 10, 0)
        r.send(ShortsVisible, t0)
        r.send(WarningElapsed, t0 + 3_000)
        r.send(Step, t0 + 4_000)
        r.send(Step, t0 + 5_000)
        assertTrue(r.send(Step, t0 + 6_000).state is AlertState.Warning) // D3: warning restarts
        assertEquals(1, r.on(21).sirens)
        r.send(WarningElapsed, t0 + 9_000)
        assertEquals(2, r.on(21).sirens)
        assertEquals(1, r.on(21).sessions) // still the same visible period
    }

    @Test
    fun ac1_redetectAfterSteps_zeroWarningDelay_countsNewSiren() {
        val r = Run(cfg.copy(warningDelayMs = 0L))
        val t0 = ms(21, 10, 0)
        assertEquals(AlertState.Siren(3), r.send(ShortsVisible, t0).state)
        r.send(Step, t0 + 1_000)
        r.send(Step, t0 + 2_000)
        assertEquals(AlertState.Siren(3), r.send(Step, t0 + 3_000).state)
        assertEquals(DailyStats(day(21), sessions = 1, sirens = 2, stepsWalked = 3), r.on(21))
    }

    @Test
    fun ac1_screenOff_closesWatchPeriod() {
        val r = Run()
        val t0 = ms(21, 10, 0)
        r.send(ShortsVisible, t0)
        r.send(WarningElapsed, t0 + 3_000)
        val off = r.send(ScreenOff, ms(21, 10, 2))
        assertEquals(AlertSnapshot(AlertState.Idle, shortsVisible = false), off)
        assertEquals(DailyStats(day(21), sessions = 1, sirens = 1, watchMs = 120_000), r.on(21))
        assertEquals(0L, r.tracker.openSessionMs(ms(21, 10, 3)))
        assertEquals(emptyList<StatsDelta>(), r.flush(ms(21, 10, 3))) // already closed
    }

    @Test
    fun ac1_screenOffDuringWarning_isNotResisted() {
        val r = Run()
        val t0 = ms(21, 10, 0)
        r.send(ShortsVisible, t0)
        r.send(ScreenOff, t0 + 1_000)
        assertEquals(DailyStats(day(21), sessions = 1, watchMs = 1_000), r.on(21))
    }

    @Test
    fun ac1_callDuringWarning_isNotResisted_watchEndsOnGone() {
        val r = Run()
        val t0 = ms(21, 10, 0)
        r.send(ShortsVisible, t0)
        r.inCall = true
        assertEquals(AlertState.Idle, r.send(CallStarted, t0 + 1_000).state)
        r.send(ShortsGone, t0 + 4_000)
        assertEquals(DailyStats(day(21), sessions = 1, watchMs = 4_000), r.on(21))
    }

    @Test
    fun ac1_sleepWindow_sessionWithoutSiren() {
        val r = Run().apply { inSleepWindow = true }
        val t0 = ms(21, 23, 30)
        assertEquals(AlertState.SleepAlert, r.send(ShortsVisible, t0).state)
        r.send(ShortsGone, t0 + 10_000)
        assertEquals(DailyStats(day(21), sessions = 1, watchMs = 10_000), r.on(21))
    }

    @Test
    fun ac1_stepsUnavailable_noSirenCounted() {
        val r = Run().apply { stepsAvailable = false }
        val t0 = ms(21, 10, 0)
        r.send(ShortsVisible, t0)
        assertEquals(AlertState.Idle, r.send(WarningElapsed, t0 + 3_000).state) // E6: hint, no siren
        assertEquals(DailyStats(day(21), sessions = 1), r.on(21))
    }

    @Test
    fun ac1_noStatisticChanged_emitsNothing() {
        val r = Run()
        val t0 = ms(21, 10, 0)
        r.send(ShortsGone, t0)
        r.send(WarningElapsed, t0 + 1_000)
        r.send(ScreenOff, t0 + 2_000)
        assertEquals(emptyList<StatsDelta>(), r.deltas)
    }

    // ---- AC1, D8 free time (Allowed) ----

    @Test
    fun ac1_allowed_thenLeave_sessionAndWatch_notResisted() {
        val r = Run().apply { allowanceLeftMs = 10 * 60_000L }
        val t0 = ms(21, 10, 0)
        assertTrue(r.send(ShortsVisible, t0).state is AlertState.Allowed)
        r.send(Step, t0 + 10_000) // no counter changes while Allowed
        r.send(EmergencyUnlock, t0 + 20_000)
        assertEquals(AlertState.Idle, r.send(ShortsGone, t0 + 60_000).state)
        assertEquals(DailyStats(day(21), sessions = 1, watchMs = 60_000), r.on(21))
    }

    @Test
    fun ac1_allowed_elapsed_warning_thenLeave_resisted() {
        val r = Run().apply { allowanceLeftMs = 60_000L }
        val t0 = ms(21, 10, 0)
        assertTrue(r.send(ShortsVisible, t0).state is AlertState.Allowed)
        r.allowanceLeftMs = 0L // used up when the timer fires (FIX1 L-A4: >= 1 s left would re-enter Allowed)
        assertTrue(r.send(AllowanceElapsed, t0 + 60_000).state is AlertState.Warning)
        assertEquals(AlertState.Idle, r.send(ShortsGone, t0 + 62_000).state)
        assertEquals(DailyStats(day(21), sessions = 1, resisted = 1, watchMs = 62_000), r.on(21))
    }

    @Test
    fun ac1_allowed_elapsed_zeroWarningDelay_countsSiren() {
        val r = Run(cfg.copy(warningDelayMs = 0L)).apply { allowanceLeftMs = 60_000L }
        val t0 = ms(21, 10, 0)
        assertTrue(r.send(ShortsVisible, t0).state is AlertState.Allowed)
        r.allowanceLeftMs = 0L // used up when the timer fires (FIX1 L-A4)
        assertEquals(AlertState.Siren(3), r.send(AllowanceElapsed, t0 + 60_000).state)
        assertEquals(DailyStats(day(21), sessions = 1, sirens = 1), r.on(21))
    }

    // ---- AC2: watch time ----

    @Test
    fun ac2_visible10to1005_is300000ms() {
        val r = Run()
        r.send(ShortsVisible, ms(21, 10, 0, 0))
        r.send(ShortsGone, ms(21, 10, 5, 0))
        assertEquals(300_000L, r.on(21).watchMs)
    }

    @Test
    fun ac2_periodAcrossMidnight_splitPerDay() {
        val r = Run()
        r.send(ShortsVisible, ms(21, 23, 59))
        r.send(ShortsGone, ms(22, 0, 1))
        assertEquals(60_000L, r.on(21).watchMs)
        assertEquals(60_000L, r.on(22).watchMs)
        assertEquals(1, r.on(21).sessions) // counters dated by the event time
        assertEquals(1, r.on(22).resisted)
    }

    @Test
    fun ac2_periodOverSeveralDays_oneDeltaPerDay() {
        val r = Run()
        r.send(ShortsVisible, ms(21, 22, 0))
        r.send(ShortsGone, ms(23, 1, 0))
        val watch = r.deltas.filter { it.watchMs > 0 }
        assertEquals(
            listOf(
                StatsDelta(day(21), watchMs = 2 * 3_600_000L),
                StatsDelta(day(22), watchMs = 24 * 3_600_000L),
                StatsDelta(day(23), watchMs = 3_600_000L),
            ),
            watch,
        )
    }

    @Test
    fun ac2_openSessionMs_onlyTodaysPart() {
        val r = Run()
        assertEquals(0L, r.tracker.openSessionMs(ms(21, 23, 0)))
        r.send(ShortsVisible, ms(21, 23, 59, 0))
        assertEquals(30_000L, r.tracker.openSessionMs(ms(21, 23, 59, 30)))
        assertEquals(60_000L, r.tracker.openSessionMs(ms(22, 0, 1, 0)))
        r.send(ShortsGone, ms(22, 0, 2, 0))
        assertEquals(0L, r.tracker.openSessionMs(ms(22, 0, 3, 0)))
    }

    @Test
    fun ac2_flush_closesPeriodOnce() {
        val r = Run()
        r.send(ShortsVisible, ms(21, 10, 0))
        assertEquals(listOf(StatsDelta(day(21), watchMs = 600_000L)), r.flush(ms(21, 10, 10)))
        assertEquals(emptyList<StatsDelta>(), r.flush(ms(21, 10, 20)))
        assertEquals(0L, r.tracker.openSessionMs(ms(21, 10, 20)))
        r.send(ShortsGone, ms(21, 10, 30)) // period already closed: no more watch time
        assertEquals(600_000L, r.on(21).watchMs)
    }

    @Test
    fun ac2_flush_acrossMidnight_splits() {
        val r = Run()
        r.send(ShortsVisible, ms(21, 23, 58))
        assertEquals(
            listOf(StatsDelta(day(21), watchMs = 120_000L), StatsDelta(day(22), watchMs = 30_000L)),
            r.flush(ms(22, 0, 0, 30)),
        )
    }

    @Test
    fun ac2_flush_withoutOpenPeriod_isEmpty() {
        assertEquals(emptyList<StatsDelta>(), StatsTracker { seoul }.flush(ms(21, 10, 0)))
    }

    @Test
    fun ac2_clockWentBackwards_noWatchTime() {
        val r = Run()
        r.send(ShortsVisible, ms(21, 10, 0))
        r.send(ShortsGone, ms(21, 9, 0))
        assertEquals(0L, r.on(21).watchMs)
        assertEquals(1, r.on(21).resisted)
    }

    // ---- M16 L3: checkpoint ----

    @Test
    fun m16l3_checkpoint_recordsSoFarAndReopens_totalUnchanged() {
        val r = Run()
        r.send(ShortsVisible, ms(21, 10, 0))
        val first = r.tracker.checkpoint(ms(21, 10, 1))
        assertEquals(listOf(StatsDelta(day(21), watchMs = 60_000L)), first)
        r.deltas += first
        // Reopened at the checkpoint: recorded + open part = real watch time so far.
        assertEquals(30_000L, r.tracker.openSessionMs(ms(21, 10, 1, 30)))
        val second = r.tracker.checkpoint(ms(21, 10, 2))
        assertEquals(listOf(StatsDelta(day(21), watchMs = 60_000L)), second)
        r.deltas += second
        r.send(ShortsGone, ms(21, 10, 2, 30))
        assertEquals(150_000L, r.on(21).watchMs)
        assertEquals(1, r.on(21).sessions) // a checkpoint is not a new session
        assertEquals(emptyList<StatsDelta>(), r.flush(ms(21, 10, 3)))
    }

    @Test
    fun m16l3_checkpoint_acrossMidnight_splitsAndReopensAtNow() {
        val r = Run()
        r.send(ShortsVisible, ms(21, 23, 59, 30))
        assertEquals(
            listOf(StatsDelta(day(21), watchMs = 30_000L), StatsDelta(day(22), watchMs = 30_000L)),
            r.tracker.checkpoint(ms(22, 0, 0, 30)),
        )
        assertEquals(60_000L, r.tracker.openSessionMs(ms(22, 0, 1, 30)))
        assertEquals(listOf(StatsDelta(day(22), watchMs = 60_000L)), r.flush(ms(22, 0, 1, 30)))
    }

    @Test
    fun m16l3_checkpoint_withoutOpenPeriod_isNoOp() {
        val t = StatsTracker { seoul }
        assertEquals(emptyList<StatsDelta>(), t.checkpoint(ms(21, 10, 0)))
        assertEquals(0L, t.openSessionMs(ms(21, 10, 1)))
        assertEquals(emptyList<StatsDelta>(), t.flush(ms(21, 10, 1))) // still nothing open
        val r = Run()
        r.send(ShortsVisible, ms(21, 10, 0))
        r.send(ShortsGone, ms(21, 10, 1))
        assertEquals(emptyList<StatsDelta>(), r.tracker.checkpoint(ms(21, 10, 2))) // closed period: no-op
        assertEquals(60_000L, r.on(21).watchMs)
    }

    @Test
    fun m16l3_checkpoint_clockWentBackwards_noWatchTime_reopensAtNow() {
        val r = Run()
        r.send(ShortsVisible, ms(21, 10, 0))
        assertEquals(emptyList<StatsDelta>(), r.tracker.checkpoint(ms(21, 9, 0)))
        assertEquals(listOf(StatsDelta(day(21), watchMs = 60_000L)), r.flush(ms(21, 9, 1)))
    }

    @Test
    fun ac2_daysFollowTheZone() {
        // 08:30 KST = 23:30 UTC on the previous date.
        val t = ms(21, 8, 30)
        val seoulRun = Run(zone = seoul)
        seoulRun.send(ShortsVisible, t)
        assertEquals(1, seoulRun.on(21).sessions)
        val utcRun = Run(zone = ZoneOffset.UTC)
        utcRun.send(ShortsVisible, t)
        assertEquals(1, utcRun.on(20).sessions)
        // Midnight split follows the zone too: 08:30 → 09:01 KST crosses UTC midnight (09:00 KST) only.
        seoulRun.send(ShortsGone, ms(21, 9, 1))
        utcRun.send(ShortsGone, ms(21, 9, 1))
        assertEquals(31 * 60_000L, seoulRun.on(21).watchMs)
        assertEquals(30 * 60_000L, utcRun.on(20).watchMs)
        assertEquals(60_000L, utcRun.on(21).watchMs)
    }
}
