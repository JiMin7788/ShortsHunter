package com.shortshunter.app.alert

import com.shortshunter.app.alert.AlertEffect.CancelAllowanceEnd
import com.shortshunter.app.alert.AlertEffect.CancelVibration
import com.shortshunter.app.alert.AlertEffect.CancelWarning
import com.shortshunter.app.alert.AlertEffect.EmergencyRejected
import com.shortshunter.app.alert.AlertEffect.HideOverlay
import com.shortshunter.app.alert.AlertEffect.PlayUnlockSound
import com.shortshunter.app.alert.AlertEffect.RecordEmergency
import com.shortshunter.app.alert.AlertEffect.ScheduleAllowanceEnd
import com.shortshunter.app.alert.AlertEffect.ScheduleWarning
import com.shortshunter.app.alert.AlertEffect.ShowOverlay
import com.shortshunter.app.alert.AlertEffect.StartSiren
import com.shortshunter.app.alert.AlertEffect.StartSteps
import com.shortshunter.app.alert.AlertEffect.StopSiren
import com.shortshunter.app.alert.AlertEffect.StopSteps
import com.shortshunter.app.alert.AlertEffect.UpdateSiren
import com.shortshunter.app.alert.AlertEffect.Vibrate
import com.shortshunter.app.alert.AlertEvent.AllowanceElapsed
import com.shortshunter.app.alert.AlertEvent.CallStarted
import com.shortshunter.app.alert.AlertEvent.EmergencyUnlock
import com.shortshunter.app.alert.AlertEvent.ScreenOff
import com.shortshunter.app.alert.AlertEvent.ShortsGone
import com.shortshunter.app.alert.AlertEvent.ShortsVisible
import com.shortshunter.app.alert.AlertEvent.Step
import com.shortshunter.app.alert.AlertEvent.StepsUnavailable
import com.shortshunter.app.alert.AlertEvent.WarningElapsed
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AlertStateMachineTest {

    private val now = 1_000_000L
    private val cfg = AlertConfig(
        vibrationCount = 3,
        warningDelayMs = 3_000L,
        sirenVolume = 0.8f,
        unlockSteps = 3,
        stopSirenOnExit = false,
        emergencyDailyLimit = 3,
        strictWindowMs = 30 * 60_000L,
    )
    private val env = AlertEnv(nowMs = now, inSleepWindow = false, inCall = false, emergencyUsedToday = 0)

    private val warningStop = listOf(CancelWarning, CancelVibration, HideOverlay)
    private val sirenStop = listOf(StopSiren, StopSteps, CancelVibration, HideOverlay)
    /** D15: a walked unlock = the siren stop effects, then the unlock sound (before any D3 re-detect effects). */
    private val unlockStop = sirenStop + PlayUnlockSound(cfg.sirenVolume)
    private val sleepStop = listOf(CancelVibration, HideOverlay)

    private fun r(s: AlertSnapshot, e: AlertEvent, en: AlertEnv = env, c: AlertConfig = cfg) =
        AlertStateMachine.reduce(s, e, en, c)

    private fun warningEffects(c: AlertConfig = cfg, secs: Int = 3) =
        listOf(Vibrate(c.vibrationCount), ShowOverlay(OverlayModel.Warning(secs)), ScheduleWarning(c.warningDelayMs))

    private fun sirenEntry(c: AlertConfig = cfg, left: Int = 3) =
        listOf(StartSiren(c.sirenVolume), ShowOverlay(OverlayModel.Siren(c.unlockSteps, left)), StartSteps)

    private val idleVisible = AlertSnapshot(shortsVisible = true)
    private val warningSnap = AlertSnapshot(AlertState.Warning(now + 3_000L), shortsVisible = true)
    private val sirenSnap = AlertSnapshot(AlertState.Siren(3), shortsVisible = true)
    private val sleepSnap = AlertSnapshot(AlertState.SleepAlert, shortsVisible = true)

    // ---- AC1 ----
    @Test
    fun ac1_happyPath_idleWarningSirenStepsIdle() {
        val t1 = r(AlertSnapshot(), ShortsVisible)
        assertEquals(AlertSnapshot(AlertState.Warning(now + 3_000L), shortsVisible = true), t1.snapshot)
        assertEquals(warningEffects(), t1.effects)

        val t2 = r(t1.snapshot, WarningElapsed)
        assertEquals(AlertSnapshot(AlertState.Siren(3), shortsVisible = true), t2.snapshot)
        assertEquals(sirenEntry(), t2.effects)

        val gone = r(t2.snapshot, ShortsGone)
        assertEquals(AlertSnapshot(AlertState.Siren(3), shortsVisible = false), gone.snapshot)
        assertEquals(emptyList<AlertEffect>(), gone.effects)

        val s1 = r(gone.snapshot, Step)
        assertEquals(AlertState.Siren(2), s1.snapshot.state)
        assertEquals(listOf(ShowOverlay(OverlayModel.Siren(2, 3)), UpdateSiren(2, 3)), s1.effects)
        val s2 = r(s1.snapshot, Step)
        assertEquals(AlertState.Siren(1), s2.snapshot.state)
        assertEquals(listOf(ShowOverlay(OverlayModel.Siren(1, 3)), UpdateSiren(1, 3)), s2.effects)
        val s3 = r(s2.snapshot, Step)
        assertEquals(AlertSnapshot(), s3.snapshot)
        assertEquals(unlockStop, s3.effects)
    }

    // ---- AC2 ----
    @Test
    fun ac2_shortsGoneDuringWarningCancels() {
        val t = r(warningSnap, ShortsGone)
        assertEquals(AlertSnapshot(), t.snapshot)
        assertEquals(warningStop, t.effects)
    }

    @Test
    fun ac2_shortsVisibleDuringWarningIsNoOp() {
        val t = r(warningSnap, ShortsVisible)
        assertEquals(warningSnap, t.snapshot)
        assertEquals(emptyList<AlertEffect>(), t.effects)
    }

    // ---- AC3 ----
    @Test
    fun ac3_d1_sirenPersistsOnExitAndUnlocksBySteps() {
        val gone = r(sirenSnap, ShortsGone)
        assertEquals(AlertSnapshot(AlertState.Siren(3), shortsVisible = false), gone.snapshot)
        assertEquals(emptyList<AlertEffect>(), gone.effects)
        var s = gone.snapshot
        repeat(2) { s = r(s, Step).snapshot }
        val last = r(s, Step)
        assertEquals(AlertSnapshot(), last.snapshot)
        assertEquals(unlockStop, last.effects)
    }

    @Test
    fun ac3_d1_stopSirenOnExitTrueStops() {
        val t = r(sirenSnap, ShortsGone, c = cfg.copy(stopSirenOnExit = true))
        assertEquals(AlertSnapshot(), t.snapshot)
        assertEquals(sirenStop, t.effects)
    }

    @Test
    fun ac3_shortsVisibleDuringSirenOnlySetsFlag() {
        val s = AlertSnapshot(AlertState.Siren(2), shortsVisible = false)
        val t = r(s, ShortsVisible)
        assertEquals(s.copy(shortsVisible = true), t.snapshot)
        assertEquals(emptyList<AlertEffect>(), t.effects)
    }

    // ---- AC4 ----
    @Test
    fun ac4_d3_stepsCompletedWhileVisibleRestartsWarning() {
        val t = r(AlertSnapshot(AlertState.Siren(1), shortsVisible = true), Step)
        assertEquals(AlertSnapshot(AlertState.Warning(now + 3_000L), shortsVisible = true), t.snapshot)
        assertEquals(unlockStop + warningEffects(), t.effects)
    }

    @Test
    fun ac4_d3_stepsCompletedAfterShortsGoneGoesIdle() {
        val t = r(AlertSnapshot(AlertState.Siren(1), shortsVisible = false), Step)
        assertEquals(AlertSnapshot(), t.snapshot)
        assertEquals(unlockStop, t.effects)
    }

    // ---- AC5 ----
    @Test
    fun ac5_screenOffFromEveryState() {
        val strict = now + 5_000L
        val cases = listOf(
            AlertSnapshot(shortsVisible = true, rearmRequired = true, strictUntilMs = strict) to emptyList<AlertEffect>(),
            warningSnap.copy(strictUntilMs = strict) to warningStop,
            sirenSnap.copy(strictUntilMs = strict) to sirenStop,
            sleepSnap.copy(strictUntilMs = strict) to sleepStop,
        )
        for ((s, expected) in cases) {
            val t = r(s, ScreenOff)
            assertEquals("state from ${s.state}", AlertState.Idle, t.snapshot.state)
            assertFalse(t.snapshot.shortsVisible)
            assertFalse("rearm cleared (FIX1 L-A1)", t.snapshot.rearmRequired)
            assertEquals("strict unchanged", s.strictUntilMs, t.snapshot.strictUntilMs)
            assertEquals("effects from ${s.state}", expected, t.effects)
        }
    }

    // ---- FIX1 L-A1: ScreenOff clears the re-arm (no ShortsGone follows a screen off), strict window kept ----
    @Test
    fun lA1_emergencyOnShortsThenScreenOff_nextShortsInStrictWindowGoesStraightToSiren() {
        val unlocked = r(sirenSnap, EmergencyUnlock).snapshot
        assertTrue(unlocked.rearmRequired)
        val off = r(unlocked, ScreenOff)
        assertEquals(
            AlertSnapshot(strictUntilMs = unlocked.strictUntilMs), // Idle, not visible, re-arm cleared
            off.snapshot,
        )
        assertEquals(emptyList<AlertEffect>(), off.effects)

        // Screen on, Shorts again (no ShortsGone in between): strict window -> siren at once.
        val strictEnv = env.copy(nowMs = now + 60_000L, emergencyUsedToday = 1)
        val again = r(off.snapshot, ShortsVisible, strictEnv)
        assertEquals(AlertState.Siren(3), again.snapshot.state)
        assertEquals(listOf(Vibrate(3)) + sirenEntry(left = 2), again.effects)
    }

    @Test
    fun lA1_emergencyOnShortsThenScreenOff_nextShortsAfterStrictWindowWarns() {
        val off = r(r(sirenSnap, EmergencyUnlock).snapshot, ScreenOff).snapshot
        val later = env.copy(nowMs = now + cfg.strictWindowMs, emergencyUsedToday = 1)
        val again = r(off, ShortsVisible, later)
        assertEquals(AlertState.Warning(now + cfg.strictWindowMs + 3_000L), again.snapshot.state)
        assertEquals(warningEffects(), again.effects)
    }

    @Test
    fun lA1_stepsUnavailableRearmThenScreenOff_nextShortsAlertsAgain() {
        val rearmed = r(warningSnap, WarningElapsed, noSteps).snapshot
        assertTrue(rearmed.rearmRequired)
        val off = r(rearmed, ScreenOff).snapshot
        assertEquals(AlertSnapshot(), off)
        val again = r(off, ShortsVisible)
        assertEquals(AlertState.Warning(now + 3_000L), again.snapshot.state)
        assertEquals(warningEffects(), again.effects)
    }

    // ---- AC6 ----
    @Test
    fun ac6_callStartedFromEveryState() {
        val cases = listOf(
            idleVisible to emptyList<AlertEffect>(),
            warningSnap to warningStop,
            sirenSnap to sirenStop,
            sleepSnap to sleepStop,
        )
        for ((s, expected) in cases) {
            val t = r(s, CallStarted)
            assertEquals(s.copy(state = AlertState.Idle), t.snapshot)
            assertEquals(expected, t.effects)
        }
    }

    @Test
    fun ac6_inCallAnyEventStops() {
        val inCall = env.copy(inCall = true)
        val t1 = r(sirenSnap, Step, inCall)
        assertEquals(sirenSnap.copy(state = AlertState.Idle), t1.snapshot)
        assertEquals(sirenStop, t1.effects)

        val t2 = r(warningSnap, WarningElapsed, inCall)
        assertEquals(warningSnap.copy(state = AlertState.Idle), t2.snapshot)
        assertEquals(warningStop, t2.effects)

        val t3 = r(sirenSnap, EmergencyUnlock, inCall)
        assertEquals(sirenSnap.copy(state = AlertState.Idle), t3.snapshot)
        assertEquals(sirenStop, t3.effects) // no RecordEmergency
    }

    @Test
    fun ac6_shortsVisibleIgnoredInCallThenWarningAfterCall() {
        val inCall = env.copy(inCall = true)
        val t1 = r(AlertSnapshot(), ShortsVisible, inCall)
        assertEquals(AlertSnapshot(shortsVisible = true), t1.snapshot)
        assertEquals(emptyList<AlertEffect>(), t1.effects)

        val t2 = r(t1.snapshot, ShortsVisible, env)
        assertEquals(AlertState.Warning(now + 3_000L), t2.snapshot.state)
        assertEquals(warningEffects(), t2.effects)
    }

    @Test
    fun ac6_shortsGoneInCallClearsVisibleAndRearm() {
        val s = AlertSnapshot(shortsVisible = true, rearmRequired = true)
        val t = r(s, ShortsGone, env.copy(inCall = true))
        assertEquals(AlertSnapshot(), t.snapshot)
        assertEquals(emptyList<AlertEffect>(), t.effects)
    }

    // ---- AC7 ----
    @Test
    fun ac7_sleepDetectGoesToSleepAlert() {
        val t = r(AlertSnapshot(), ShortsVisible, env.copy(inSleepWindow = true))
        assertEquals(AlertSnapshot(AlertState.SleepAlert, shortsVisible = true), t.snapshot)
        assertEquals(listOf(Vibrate(3), ShowOverlay(OverlayModel.Sleep)), t.effects)
    }

    @Test
    fun ac7_warningElapsingInSleepGoesToSleepAlert() {
        val t = r(warningSnap, WarningElapsed, env.copy(inSleepWindow = true))
        assertEquals(sleepSnap, t.snapshot)
        assertEquals(listOf(ShowOverlay(OverlayModel.Sleep)), t.effects)
    }

    @Test
    fun ac7_shortsGoneClearsSleepAlert() {
        val t = r(sleepSnap, ShortsGone)
        assertEquals(AlertSnapshot(), t.snapshot)
        assertEquals(sleepStop, t.effects)
    }

    @Test
    fun ac7_sleepAlertOtherEventsNoOp() {
        for (e in listOf(ShortsVisible, WarningElapsed, Step, EmergencyUnlock, StepsUnavailable)) {
            val t = r(sleepSnap, e, env.copy(inSleepWindow = true))
            assertEquals(sleepSnap, t.snapshot)
            assertEquals(emptyList<AlertEffect>(), t.effects)
        }
    }

    // ---- AC8 ----
    @Test
    fun ac8_emergencyAllowedUnderLimit() {
        val t = r(sirenSnap, EmergencyUnlock, env.copy(emergencyUsedToday = 2))
        assertEquals(
            AlertSnapshot(AlertState.Idle, shortsVisible = true, rearmRequired = true, strictUntilMs = now + cfg.strictWindowMs),
            t.snapshot,
        )
        assertEquals(sirenStop + RecordEmergency(now), t.effects)
    }

    @Test
    fun ac8_emergencyWhileNotVisibleNoRearm() {
        val t = r(sirenSnap.copy(shortsVisible = false), EmergencyUnlock)
        assertFalse(t.snapshot.rearmRequired)
        assertEquals(sirenStop + RecordEmergency(now), t.effects)
    }

    @Test
    fun ac8_emergencyRejectedAtLimit() {
        val t = r(sirenSnap, EmergencyUnlock, env.copy(emergencyUsedToday = 3))
        assertEquals(sirenSnap, t.snapshot)
        assertEquals(listOf(EmergencyRejected), t.effects)
    }

    @Test
    fun ac8_emergencyOutsideSirenIsNoOp() {
        for (s in listOf(idleVisible, warningSnap, sleepSnap)) {
            val t = r(s, EmergencyUnlock)
            assertEquals(s, t.snapshot)
            assertEquals(emptyList<AlertEffect>(), t.effects)
        }
    }

    @Test
    fun ac8_strictWindowSkipsWarningThenExpires() {
        val strict = AlertSnapshot(strictUntilMs = now + 1_000L)
        val inWindow = r(strict, ShortsVisible, env.copy(emergencyUsedToday = 1))
        assertEquals(AlertSnapshot(AlertState.Siren(3), shortsVisible = true, strictUntilMs = now + 1_000L), inWindow.snapshot)
        assertEquals(listOf(Vibrate(3)) + sirenEntry(left = 2), inWindow.effects)

        val later = env.copy(nowMs = now + 1_000L)
        val expired = r(strict, ShortsVisible, later)
        assertEquals(AlertState.Warning(now + 1_000L + 3_000L), expired.snapshot.state)
        assertEquals(warningEffects(), expired.effects)
    }

    // ---- AC9 ----
    @Test
    fun ac9_rearmIgnoresShortsVisibleUntilShortsGone() {
        val afterEmergency = r(sirenSnap, EmergencyUnlock).snapshot
        val laterEnv = env.copy(nowMs = now + cfg.strictWindowMs + 1)
        val ignored = r(afterEmergency, ShortsVisible, laterEnv)
        assertEquals(afterEmergency, ignored.snapshot)
        assertEquals(emptyList<AlertEffect>(), ignored.effects)

        val gone = r(ignored.snapshot, ShortsGone, laterEnv)
        assertFalse(gone.snapshot.rearmRequired)
        assertFalse(gone.snapshot.shortsVisible)
        assertEquals(emptyList<AlertEffect>(), gone.effects)

        val again = r(gone.snapshot, ShortsVisible, laterEnv)
        assertTrue(again.snapshot.state is AlertState.Warning)
        assertEquals(warningEffects(), again.effects)
    }

    // ---- AC10 ----
    @Test
    fun ac10_stepsUnavailableUnlocksWithoutRecordAndRearms() {
        val t = r(sirenSnap, StepsUnavailable)
        assertEquals(AlertSnapshot(AlertState.Idle, shortsVisible = true, rearmRequired = true), t.snapshot)
        assertEquals(sirenStop + hint, t.effects) // no RecordEmergency, hint last

        val t2 = r(sirenSnap.copy(shortsVisible = false), StepsUnavailable)
        assertEquals(AlertSnapshot(), t2.snapshot)
        assertEquals(sirenStop + hint, t2.effects)
    }

    // ---- AC10b ----
    private val hint = ShowOverlay(OverlayModel.StepsUnavailableHint)
    private val noSteps = env.copy(stepsAvailable = false)

    @Test
    fun ac10b_warningElapsedWithoutSteps() {
        val t = r(warningSnap, WarningElapsed, noSteps)
        assertEquals(AlertSnapshot(AlertState.Idle, shortsVisible = true, rearmRequired = true), t.snapshot)
        assertEquals(listOf(hint), t.effects)
    }

    @Test
    fun ac10b_strictWindowWithoutSteps() {
        val s = AlertSnapshot(strictUntilMs = now + 1_000L)
        val t = r(s, ShortsVisible, noSteps)
        assertEquals(
            AlertSnapshot(AlertState.Idle, shortsVisible = true, rearmRequired = true, strictUntilMs = now + 1_000L),
            t.snapshot,
        )
        assertEquals(listOf(Vibrate(3), hint), t.effects)
    }

    @Test
    fun ac10b_zeroDelayWithoutSteps() {
        val t = r(AlertSnapshot(), ShortsVisible, noSteps, cfg.copy(warningDelayMs = 0L))
        assertEquals(AlertSnapshot(AlertState.Idle, shortsVisible = true, rearmRequired = true), t.snapshot)
        assertEquals(listOf(Vibrate(3), hint), t.effects)
    }

    @Test
    fun ac10b_d3RedetectWithoutSteps() {
        // D3 re-detect reaching enterSiren (delay 0) with steps now unavailable.
        val t = r(AlertSnapshot(AlertState.Siren(1), shortsVisible = true), Step, noSteps, cfg.copy(warningDelayMs = 0L))
        assertEquals(AlertSnapshot(AlertState.Idle, shortsVisible = true, rearmRequired = true), t.snapshot)
        assertEquals(unlockStop + Vibrate(3) + hint, t.effects)
    }

    @Test
    fun ac10b_rearmAfterHintHoldsUntilShortsGone() {
        val after = r(warningSnap, WarningElapsed, noSteps).snapshot
        val again = r(after, ShortsVisible, noSteps)
        assertEquals(after, again.snapshot)
        assertEquals(emptyList<AlertEffect>(), again.effects)
        val gone = r(after, ShortsGone, noSteps)
        assertEquals(AlertSnapshot(), gone.snapshot)
        assertEquals(emptyList<AlertEffect>(), gone.effects)
    }

    // ---- AC11 ----
    @Test
    fun ac11_zeroDelayGoesStraightToSirenWithVibrate() {
        val c = cfg.copy(warningDelayMs = 0L)
        val t = r(AlertSnapshot(), ShortsVisible, c = c)
        assertEquals(AlertSnapshot(AlertState.Siren(3), shortsVisible = true), t.snapshot)
        assertEquals(listOf(Vibrate(3)) + sirenEntry(c), t.effects)
    }

    @Test
    fun sirenOverlay_helperMatchesReducerCards() {
        assertEquals(OverlayModel.Siren(7, 3), AlertStateMachine.sirenOverlay(7, 0, cfg))
        assertEquals(OverlayModel.Siren(7, 1), AlertStateMachine.sirenOverlay(7, 2, cfg))
        assertEquals(OverlayModel.Siren(7, 0), AlertStateMachine.sirenOverlay(7, Int.MAX_VALUE, cfg)) // fail-closed log
    }

    // ---- AC12 ----
    @Test
    fun ac12_overlayModelsCarryCorrectValues() {
        val c = cfg.copy(warningDelayMs = 2_500L, unlockSteps = 100)
        val w = r(AlertSnapshot(), ShortsVisible, c = c)
        assertEquals(
            listOf(Vibrate(3), ShowOverlay(OverlayModel.Warning(3)), ScheduleWarning(2_500L)),
            w.effects,
        )
        assertEquals(AlertState.Warning(now + 2_500L), w.snapshot.state)

        val usedOne = env.copy(emergencyUsedToday = 1)
        val s = r(w.snapshot, WarningElapsed, usedOne, c)
        assertEquals(listOf(StartSiren(0.8f), ShowOverlay(OverlayModel.Siren(100, 2)), StartSteps), s.effects)

        val step = r(s.snapshot, Step, env.copy(emergencyUsedToday = 5), c)
        // left clamped at 0
        assertEquals(listOf(ShowOverlay(OverlayModel.Siren(99, 0)), UpdateSiren(99, 100)), step.effects)

        val exact = r(AlertSnapshot(), ShortsVisible, c = cfg.copy(warningDelayMs = 1_000L))
        assertEquals(ShowOverlay(OverlayModel.Warning(1)), exact.effects[1])
    }

    // ---- AC13 ----
    @Test
    fun ac13_staleWarningElapsedIsNoOp() {
        for (s in listOf(AlertSnapshot(), idleVisible, sirenSnap)) {
            val t = r(s, WarningElapsed)
            assertEquals(s, t.snapshot)
            assertEquals(emptyList<AlertEffect>(), t.effects)
        }
    }

    @Test
    fun idleOtherEventsNoOp() {
        for (e in listOf(Step, StepsUnavailable, EmergencyUnlock)) {
            val t = r(AlertSnapshot(), e)
            assertEquals(AlertSnapshot(), t.snapshot)
            assertEquals(emptyList<AlertEffect>(), t.effects)
        }
    }

    // ==== M14 (v2): D8 daily free time ====
    private val allowedStop = listOf(CancelAllowanceEnd, HideOverlay)
    private val free = env.copy(allowanceLeftMs = 90_000L)
    private val allowedSnap = AlertSnapshot(AlertState.Allowed(now + 90_000L), shortsVisible = true)

    private fun freeTimeEntry(leftMs: Long, minutes: Int) =
        listOf(ShowOverlay(OverlayModel.AllowanceInfo(minutes)), ScheduleAllowanceEnd(leftMs))

    // ---- M14 AC3 ----
    @Test
    fun m14ac3_freeTimeEntersAllowedWithInfoCardAndTimerOnly() {
        val t = r(AlertSnapshot(), ShortsVisible, free)
        assertEquals(AlertSnapshot(AlertState.Allowed(now + 90_000L), shortsVisible = true), t.snapshot)
        assertEquals(listOf(ShowOverlay(OverlayModel.AllowanceInfo(2)), ScheduleAllowanceEnd(90_000L)), t.effects)
    }

    @Test
    fun m14ac3_minutesLeftRoundsUpAndSaturates() {
        val cases = listOf(
            1L to 1,
            59_999L to 1,
            60_000L to 1,
            60_001L to 2,
            120 * 60_000L to 120,
            Long.MAX_VALUE - now to Int.MAX_VALUE,
        )
        for ((left, minutes) in cases) {
            val t = r(AlertSnapshot(), ShortsVisible, env.copy(allowanceLeftMs = left))
            assertEquals("left=$left", AlertState.Allowed(now + left), t.snapshot.state)
            assertEquals("left=$left", freeTimeEntry(left, minutes), t.effects)
        }
    }

    @Test
    fun m14ac3_noFreeTimeLeftGivesNormalWarning() {
        for (left in listOf(0L, -1L)) {
            val t = r(AlertSnapshot(), ShortsVisible, env.copy(allowanceLeftMs = left))
            assertEquals("left=$left", AlertState.Warning(now + 3_000L), t.snapshot.state)
            assertEquals("left=$left", warningEffects(), t.effects)
        }
    }

    @Test
    fun m14ac3_freeTimeBeatsZeroDelayAndStepsUnavailableOnEntry() {
        val cases = listOf(
            "zero delay" to (free to cfg.copy(warningDelayMs = 0L)),
            "steps unavailable" to (free.copy(stepsAvailable = false) to cfg),
        )
        for ((name, envCfg) in cases) {
            val t = r(AlertSnapshot(), ShortsVisible, envCfg.first, envCfg.second)
            assertEquals(name, AlertSnapshot(AlertState.Allowed(now + 90_000L), shortsVisible = true), t.snapshot)
            assertEquals(
                name,
                listOf(ShowOverlay(OverlayModel.AllowanceInfo(2)), ScheduleAllowanceEnd(90_000L)),
                t.effects,
            )
        }
    }

    // ---- M14 AC4 ----
    @Test
    fun m14ac4_shortsGoneFromAllowedTearsDown() {
        val t = r(allowedSnap, ShortsGone, free)
        assertEquals(AlertSnapshot(), t.snapshot)
        assertFalse(t.snapshot.shortsVisible)
        assertEquals(allowedStop, t.effects)
    }

    // ---- M14 AC5 (with FIX1 L-A4) ----
    @Test
    fun m14ac5_allowanceElapsedStartsNormalWarning() {
        // A residual allowance below 1 s (early-timer jitter) is ignored (forced to 0).
        for (left in listOf(0L, 1L, AlertStateMachine.ALLOWANCE_JITTER_MS - 1)) {
            val t = r(allowedSnap, AllowanceElapsed, env.copy(allowanceLeftMs = left))
            assertEquals("left=$left", AlertState.Warning(now + 3_000L), t.snapshot.state)
            assertTrue("left=$left", t.snapshot.shortsVisible)
            assertEquals("left=$left", warningEffects(), t.effects)
        }
    }

    // ---- FIX1 L-A4: Allowed across local midnight -> the new day's free time is honored ----
    @Test
    fun lA4_allowanceElapsedWithNewDaysFreeTime_reentersAllowed() {
        // E.g. Allowed at 23:50 with 20 min left fires at 00:10; today's free time is 60 min, 10 min of it used.
        val left = 50 * 60_000L
        val t = r(allowedSnap, AllowanceElapsed, env.copy(allowanceLeftMs = left))
        assertEquals(AlertSnapshot(AlertState.Allowed(now + left), shortsVisible = true), t.snapshot)
        assertEquals(freeTimeEntry(left, 50), t.effects)
    }

    @Test
    fun lA4_jitterThresholdIsOneSecond() {
        val jitter = AlertStateMachine.ALLOWANCE_JITTER_MS
        val atThreshold = r(allowedSnap, AllowanceElapsed, env.copy(allowanceLeftMs = jitter))
        assertEquals(AlertState.Allowed(now + 1_000L), atThreshold.snapshot.state)
        assertEquals(freeTimeEntry(1_000L, 1), atThreshold.effects)
        assertEquals(1_000L, AlertStateMachine.ALLOWANCE_JITTER_MS)
    }

    @Test
    fun lA4_newDayInsideSleepWindow_sleepStillBeatsFreeTime() {
        val t = r(allowedSnap, AllowanceElapsed, free.copy(inSleepWindow = true, allowanceLeftMs = 50 * 60_000L))
        assertEquals(sleepSnap, t.snapshot)
        assertEquals(listOf(Vibrate(3), ShowOverlay(OverlayModel.Sleep)), t.effects)
    }

    @Test
    fun m14ac5_allowanceElapsedInSleepWindowGoesToSleepAlert() {
        val t = r(allowedSnap, AllowanceElapsed, free.copy(inSleepWindow = true))
        assertEquals(sleepSnap, t.snapshot)
        assertEquals(listOf(Vibrate(3), ShowOverlay(OverlayModel.Sleep)), t.effects)
    }

    @Test
    fun m14ac5_allowanceElapsedWithZeroDelayGoesToSirenOrHint() {
        val c = cfg.copy(warningDelayMs = 0L)
        val siren = r(allowedSnap, AllowanceElapsed, env, c)
        assertEquals(AlertSnapshot(AlertState.Siren(3), shortsVisible = true), siren.snapshot)
        assertEquals(listOf(Vibrate(3)) + sirenEntry(c), siren.effects)

        val noStepsT = r(allowedSnap, AllowanceElapsed, env.copy(stepsAvailable = false), c)
        assertEquals(AlertSnapshot(AlertState.Idle, shortsVisible = true, rearmRequired = true), noStepsT.snapshot)
        assertEquals(listOf(Vibrate(3), hint), noStepsT.effects)
    }

    @Test
    fun m14ac5_fullFlowFreeTimeThenWarningThenSiren() {
        val allowed = r(AlertSnapshot(), ShortsVisible, free)
        val warning = r(allowed.snapshot, AllowanceElapsed, env)
        assertEquals(AlertState.Warning(now + 3_000L), warning.snapshot.state)
        assertEquals(warningEffects(), warning.effects)
        val siren = r(warning.snapshot, WarningElapsed, env)
        assertEquals(AlertSnapshot(AlertState.Siren(3), shortsVisible = true), siren.snapshot)
        assertEquals(sirenEntry(), siren.effects)
    }

    // ---- M14 AC6 ----
    @Test
    fun m14ac6_strictIgnoresFreeTimeUntilItExpires() {
        val strict = AlertSnapshot(strictUntilMs = now + 1_000L)
        val inWindow = r(strict, ShortsVisible, free.copy(emergencyUsedToday = 1))
        assertEquals(
            AlertSnapshot(AlertState.Siren(3), shortsVisible = true, strictUntilMs = now + 1_000L),
            inWindow.snapshot,
        )
        assertEquals(listOf(Vibrate(3)) + sirenEntry(left = 2), inWindow.effects)

        val expired = r(strict, ShortsVisible, free.copy(nowMs = now + 1_000L))
        assertEquals(AlertState.Allowed(now + 1_000L + 90_000L), expired.snapshot.state)
        assertEquals(freeTimeEntry(90_000L, 2), expired.effects)
    }

    @Test
    fun m14ac6_sleepWindowBeatsFreeTime() {
        val t = r(AlertSnapshot(), ShortsVisible, free.copy(inSleepWindow = true))
        assertEquals(sleepSnap, t.snapshot)
        assertEquals(listOf(Vibrate(3), ShowOverlay(OverlayModel.Sleep)), t.effects)
    }

    @Test
    fun m14ac6_rearmBeatsEverything() {
        val s = AlertSnapshot(rearmRequired = true, strictUntilMs = now + 1_000L)
        for (en in listOf(free, free.copy(inSleepWindow = true))) {
            val t = r(s, ShortsVisible, en)
            assertEquals(s.copy(shortsVisible = true), t.snapshot)
            assertEquals(emptyList<AlertEffect>(), t.effects)
        }
    }

    // ---- M14 AC7 ----
    @Test
    fun m14ac7_screenOffCallStartedAndInCallFromAllowedTearDown() {
        val off = r(allowedSnap, ScreenOff, free)
        assertEquals(AlertSnapshot(), off.snapshot)
        assertEquals(allowedStop, off.effects)

        val call = r(allowedSnap, CallStarted, free)
        assertEquals(idleVisible, call.snapshot)
        assertEquals(allowedStop, call.effects)

        val inCall = free.copy(inCall = true)
        for (e in listOf(ShortsVisible, Step, WarningElapsed, EmergencyUnlock, StepsUnavailable, AllowanceElapsed)) {
            val t = r(allowedSnap, e, inCall)
            assertEquals("$e", idleVisible, t.snapshot)
            assertEquals("$e", allowedStop, t.effects)
        }
        val gone = r(allowedSnap, ShortsGone, inCall)
        assertEquals(AlertSnapshot(), gone.snapshot)
        assertEquals(allowedStop, gone.effects)
    }

    // ---- M14 AC8 ----
    @Test
    fun m14ac8_staleAllowanceElapsedIsNoOp() {
        for (s in listOf(AlertSnapshot(), idleVisible, warningSnap, sirenSnap, sleepSnap)) {
            for (en in listOf(env, free, free.copy(inSleepWindow = true))) {
                val t = r(s, AllowanceElapsed, en)
                assertEquals("${s.state}", s, t.snapshot)
                assertEquals("${s.state}", emptyList<AlertEffect>(), t.effects)
            }
        }
    }

    // ---- M14 AC9 ----
    @Test
    fun m14ac9_d3AfterStepUnlockHonorsFreeTimeLeft() {
        val lastStep = AlertSnapshot(AlertState.Siren(1), shortsVisible = true)
        val withFree = r(lastStep, Step, free)
        assertEquals(allowedSnap, withFree.snapshot)
        assertEquals(unlockStop + freeTimeEntry(90_000L, 2), withFree.effects)

        val noFree = r(lastStep, Step, env)
        assertEquals(AlertSnapshot(AlertState.Warning(now + 3_000L), shortsVisible = true), noFree.snapshot)
        assertEquals(unlockStop + warningEffects(), noFree.effects)
    }

    // ---- M14 §2 Allowed rows: everything else is a no-op ----
    @Test
    fun m14_allowedIgnoresOtherEvents() {
        val envs = listOf(env, free, free.copy(inSleepWindow = true), env.copy(stepsAvailable = false))
        for (e in listOf(ShortsVisible, Step, EmergencyUnlock, StepsUnavailable, WarningElapsed)) {
            for (en in envs) {
                val t = r(allowedSnap, e, en)
                assertEquals("$e", allowedSnap, t.snapshot)
                assertEquals("$e", emptyList<AlertEffect>(), t.effects)
            }
        }
    }

    // ---- M19 FS1: sound v1 effects (D15) ----
    @Test
    fun fs1_stepWithStepsLeftEmitsUpdateSirenAfterTheCard() {
        val c = cfg.copy(unlockSteps = 100)
        val t = r(AlertSnapshot(AlertState.Siren(100), shortsVisible = true), Step, c = c)
        assertEquals(AlertState.Siren(99), t.snapshot.state)
        assertEquals(listOf(ShowOverlay(OverlayModel.Siren(99, 3)), UpdateSiren(99, 100)), t.effects)
    }

    @Test
    fun fs1_updateSirenTotalIsNeverBelowStepsRemaining() {
        // unlockSteps lowered in settings while a 50-step siren runs: total = max(unlockSteps, rem).
        val down = r(AlertSnapshot(AlertState.Siren(50), shortsVisible = true), Step, c = cfg.copy(unlockSteps = 3))
        assertEquals(UpdateSiren(49, 49), down.effects.last())
        val up = r(AlertSnapshot(AlertState.Siren(3), shortsVisible = true), Step, c = cfg.copy(unlockSteps = 10))
        assertEquals(UpdateSiren(2, 10), up.effects.last())
    }

    @Test
    fun fs1_lastStepPlaysUnlockWithConfiguredVolumeAfterStopEffects() {
        val c = cfg.copy(sirenVolume = 0.35f)
        val t = r(AlertSnapshot(AlertState.Siren(1), shortsVisible = false), Step, c = c)
        assertEquals(AlertSnapshot(), t.snapshot)
        assertEquals(sirenStop + PlayUnlockSound(0.35f), t.effects)
        assertFalse(t.effects.any { it is UpdateSiren }) // no progress effect on the last step
    }

    @Test
    fun fs1_d3RedetectIntoSirenComesAfterTheUnlockSound() {
        // Inside a strict window the D3 re-detect starts a new siren at once; StartSiren must follow PlayUnlockSound
        // so the new siren cuts the fanfare (SirenPort contract), never the other way round.
        val s = AlertSnapshot(AlertState.Siren(1), shortsVisible = true, strictUntilMs = now + 60_000L)
        val t = r(s, Step)
        assertEquals(AlertState.Siren(3), t.snapshot.state)
        assertEquals(unlockStop + Vibrate(3) + sirenEntry(), t.effects)
        assertTrue(t.effects.indexOf(PlayUnlockSound(0.8f)) < t.effects.indexOf(StartSiren(0.8f)))
    }

    @Test
    fun fs1_d3RedetectIntoSleepAlertKeepsTheUnlockSound() {
        val t = r(AlertSnapshot(AlertState.Siren(1), shortsVisible = true), Step, env.copy(inSleepWindow = true))
        assertEquals(AlertState.SleepAlert, t.snapshot.state)
        assertEquals(unlockStop + Vibrate(3) + ShowOverlay(OverlayModel.Sleep), t.effects)
    }

    @Test
    fun fs1_neverOnEmergencyScreenOffCallStepsUnavailableOrD1Exit() {
        val last = AlertSnapshot(AlertState.Siren(1), shortsVisible = true)
        val cases = listOf(
            r(last, EmergencyUnlock),
            r(last, EmergencyUnlock, env.copy(emergencyUsedToday = 3)), // rejected
            r(last, ScreenOff),
            r(last, CallStarted),
            r(last, Step, env.copy(inCall = true)), // the last step walked during a call
            r(last, StepsUnavailable),
            r(last, ShortsGone, c = cfg.copy(stopSirenOnExit = true)), // D1 exit
        )
        for (t in cases) {
            assertFalse("$t", t.effects.any { it is PlayUnlockSound || it is UpdateSiren })
        }
    }

    @Test
    fun fs1_soundEffectsOnlyFromStepsWalkedInSiren() {
        val states = listOf(
            AlertState.Idle, AlertState.Warning(now + 3_000L), AlertState.Siren(3), AlertState.Siren(1),
            AlertState.SleepAlert, AlertState.Allowed(now + 60_000L),
        )
        val events = listOf(
            ShortsVisible, ShortsGone, WarningElapsed, Step, ScreenOff, CallStarted, EmergencyUnlock,
            StepsUnavailable, AllowanceElapsed,
        )
        val envs = listOf(
            env, env.copy(inCall = true), env.copy(inSleepWindow = true), env.copy(stepsAvailable = false),
            env.copy(allowanceLeftMs = 90_000L),
        )
        for (st in states) for (vis in listOf(true, false)) for (e in events) for (en in envs) for (exit in listOf(true, false)) {
            val t = r(AlertSnapshot(st, shortsVisible = vis), e, en, cfg.copy(stopSirenOnExit = exit))
            val walked = st is AlertState.Siren && e == Step && !en.inCall
            val label = "$st vis=$vis $e $en exit=$exit"
            val unlocks = t.effects.filterIsInstance<PlayUnlockSound>()
            val updates = t.effects.filterIsInstance<UpdateSiren>()
            if (walked && st == AlertState.Siren(1)) {
                assertEquals(label, listOf(PlayUnlockSound(cfg.sirenVolume)), unlocks)
                assertEquals(label, sirenStop + unlocks, t.effects.take(sirenStop.size + 1)) // stop first, then sound
                assertEquals(label, emptyList<UpdateSiren>(), updates)
            } else if (walked) {
                assertEquals(label, listOf(UpdateSiren(2, 3)), updates)
                assertEquals(label, emptyList<PlayUnlockSound>(), unlocks)
            } else {
                assertEquals(label, emptyList<AlertEffect>(), unlocks + updates)
            }
        }
    }
}
