package com.shortshunter.app.alert

import com.shortshunter.app.alert.AlertEffect.CancelVibration
import com.shortshunter.app.alert.AlertEffect.CancelWarning
import com.shortshunter.app.alert.AlertEffect.EmergencyRejected
import com.shortshunter.app.alert.AlertEffect.HideOverlay
import com.shortshunter.app.alert.AlertEffect.RecordEmergency
import com.shortshunter.app.alert.AlertEffect.ScheduleWarning
import com.shortshunter.app.alert.AlertEffect.ShowOverlay
import com.shortshunter.app.alert.AlertEffect.StartSiren
import com.shortshunter.app.alert.AlertEffect.StartSteps
import com.shortshunter.app.alert.AlertEffect.StopSiren
import com.shortshunter.app.alert.AlertEffect.StopSteps
import com.shortshunter.app.alert.AlertEffect.Vibrate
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
        assertEquals(listOf(ShowOverlay(OverlayModel.Siren(2, 3))), s1.effects)
        val s2 = r(s1.snapshot, Step)
        assertEquals(AlertState.Siren(1), s2.snapshot.state)
        assertEquals(listOf(ShowOverlay(OverlayModel.Siren(1, 3))), s2.effects)
        val s3 = r(s2.snapshot, Step)
        assertEquals(AlertSnapshot(), s3.snapshot)
        assertEquals(sirenStop, s3.effects)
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
        assertEquals(sirenStop, last.effects)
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
        assertEquals(sirenStop + warningEffects(), t.effects)
    }

    @Test
    fun ac4_d3_stepsCompletedAfterShortsGoneGoesIdle() {
        val t = r(AlertSnapshot(AlertState.Siren(1), shortsVisible = false), Step)
        assertEquals(AlertSnapshot(), t.snapshot)
        assertEquals(sirenStop, t.effects)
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
            assertEquals("rearm unchanged", s.rearmRequired, t.snapshot.rearmRequired)
            assertEquals("strict unchanged", s.strictUntilMs, t.snapshot.strictUntilMs)
            assertEquals("effects from ${s.state}", expected, t.effects)
        }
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
        assertEquals(sirenStop + Vibrate(3) + hint, t.effects)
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
        assertEquals(listOf(ShowOverlay(OverlayModel.Siren(99, 0))), step.effects) // left clamped at 0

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
}
