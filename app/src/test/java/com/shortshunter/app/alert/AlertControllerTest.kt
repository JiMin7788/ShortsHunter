package com.shortshunter.app.alert

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class AlertControllerTest {

    /** Shared ordered call log across all fakes. */
    private val log = ArrayList<String>()

    private inner class FakeVibration : VibrationPort {
        override fun pulse(count: Int) { log += "vibrate($count)" }
        override fun cancel() { log += "vibrate.cancel" }
    }

    private inner class FakeSiren : SirenPort {
        var playing = false
        override fun start(volume: Float) { playing = true; log += "siren.start($volume)" }
        override fun stop() { playing = false; log += "siren.stop" }
    }

    private inner class FakeOverlay : OverlayPort {
        var shown: OverlayModel? = null
        var onTap: (() -> Unit)? = null
        override fun show(model: OverlayModel, onEmergencyTap: () -> Unit) {
            shown = model; onTap = onEmergencyTap; log += "overlay.show($model)"
        }
        override fun hide() { shown = null; onTap = null; log += "overlay.hide" }
    }

    private inner class FakeSteps : StepPort {
        /** Result of start(); false simulates registerListener failing despite isAvailable() = true. */
        var available = true
        /** Result of isAvailable() (sensor + permission pre-check, sampled per event). */
        var preCheck = true
        var onStep: (() -> Unit)? = null
        override fun isAvailable(): Boolean = preCheck
        override fun start(onStep: () -> Unit): Boolean {
            log += "steps.start"
            if (!available) return false
            this.onStep = onStep
            return true
        }
        override fun stop() { onStep = null; log += "steps.stop" }
    }

    private inner class FakeTimer : TimerPort {
        var pending: (() -> Unit)? = null
        var delay = -1L
        override fun schedule(delayMs: Long, action: () -> Unit) {
            pending = action; delay = delayMs; log += "timer.schedule($delayMs)"
        }
        override fun cancel() { pending = null; log += "timer.cancel" }
        fun fire() { val a = pending; pending = null; a?.invoke() }
    }

    private inner class FakeEmergencyLog : EmergencyLogPort {
        val records = ArrayList<Long>()
        override fun usedToday(nowMs: Long): Int = records.size
        override fun record(atMs: Long) { records += atMs; log += "emergency.record($atMs)" }
    }

    private class FakeEnv : EnvPort {
        var now = 1_000_000L
        var sleep = false
        var call = false
        override fun nowMs(): Long = now
        override fun inSleepWindow(nowMs: Long): Boolean = sleep
        override fun inCall(): Boolean = call
    }

    private lateinit var vibration: FakeVibration
    private lateinit var siren: FakeSiren
    private lateinit var overlay: FakeOverlay
    private lateinit var steps: FakeSteps
    private lateinit var timer: FakeTimer
    private lateinit var emergency: FakeEmergencyLog
    private lateinit var env: FakeEnv
    private var cfg = AlertConfig(vibrationCount = 3, warningDelayMs = 3_000L, sirenVolume = 0.5f, unlockSteps = 3)
    private lateinit var c: AlertController

    @Before
    fun setUp() {
        log.clear()
        vibration = FakeVibration()
        siren = FakeSiren()
        overlay = FakeOverlay()
        steps = FakeSteps()
        timer = FakeTimer()
        emergency = FakeEmergencyLog()
        env = FakeEnv()
        c = AlertController(vibration, siren, overlay, steps, timer, emergency, env, { cfg })
    }

    private fun toSiren() {
        c.dispatch(AlertEvent.ShortsVisible)
        timer.fire()
        log.clear()
    }

    // ---- AC1 ----

    @Test
    fun shortsVisible_vibratesShowsWarningAndSchedulesTimer_inOrder() {
        c.dispatch(AlertEvent.ShortsVisible)
        assertEquals(
            listOf("vibrate(3)", "overlay.show(${OverlayModel.Warning(3)})", "timer.schedule(3000)"),
            log,
        )
        assertEquals(AlertState.Warning(1_003_000L), c.snapshot.state)
        assertTrue(c.snapshot.shortsVisible)
    }

    @Test
    fun warningElapsedViaTimer_startsSirenOverlayAndSteps_inOrder() {
        c.dispatch(AlertEvent.ShortsVisible)
        log.clear()
        timer.fire()
        assertEquals(
            listOf("siren.start(0.5)", "overlay.show(${OverlayModel.Siren(3, 3)})", "steps.start"),
            log,
        )
        assertEquals(AlertState.Siren(3), c.snapshot.state)
        assertTrue(siren.playing)
    }

    @Test
    fun shortsGoneDuringWarning_cancelsEverything() {
        c.dispatch(AlertEvent.ShortsVisible)
        log.clear()
        c.dispatch(AlertEvent.ShortsGone)
        assertEquals(listOf("timer.cancel", "vibrate.cancel", "overlay.hide"), log)
        assertEquals(AlertState.Idle, c.snapshot.state)
        assertNull(timer.pending)
    }

    @Test
    fun stepsUnlock_afterLeavingShorts_stopsSirenAndGoesIdle() {
        toSiren()
        c.dispatch(AlertEvent.ShortsGone) // D1: siren keeps going
        assertTrue(siren.playing)
        val onStep = steps.onStep!!
        onStep(); onStep()
        assertEquals(AlertState.Siren(1), c.snapshot.state)
        assertEquals(OverlayModel.Siren(1, 3), overlay.shown)
        log.clear()
        onStep()
        assertEquals(listOf("siren.stop", "steps.stop", "vibrate.cancel", "overlay.hide"), log)
        assertEquals(AlertState.Idle, c.snapshot.state)
        assertFalse(siren.playing)
    }

    @Test
    fun stepsUnlock_whileStillOnShorts_restartsWarning_D3() {
        toSiren()
        val onStep = steps.onStep!!
        repeat(3) { onStep() }
        assertEquals(AlertState.Warning(1_003_000L), c.snapshot.state)
        assertTrue(log.contains("siren.stop"))
        assertEquals("timer.schedule(3000)", log.last())
    }

    @Test
    fun configIsReadPerEvent() {
        c.dispatch(AlertEvent.ShortsVisible)
        cfg = cfg.copy(unlockSteps = 7)
        timer.fire()
        assertEquals(AlertState.Siren(7), c.snapshot.state)
    }

    @Test
    fun envIsSampledPerEvent_sleepWindowGivesSleepAlert() {
        env.sleep = true
        c.dispatch(AlertEvent.ShortsVisible)
        assertEquals(AlertState.SleepAlert, c.snapshot.state)
        assertEquals(listOf("vibrate(3)", "overlay.show(${OverlayModel.Sleep})"), log)
    }

    @Test
    fun inCall_detectionIgnored() {
        env.call = true
        c.dispatch(AlertEvent.ShortsVisible)
        assertEquals(AlertState.Idle, c.snapshot.state)
        assertTrue(c.snapshot.shortsVisible)
        assertTrue(log.isEmpty())
    }

    // ---- AC2 ----

    @Test
    fun stepsUnavailable_isQueuedAndProcessedAfterCurrentEffects() {
        steps.available = false
        c.dispatch(AlertEvent.ShortsVisible)
        log.clear()
        timer.fire()
        // isAvailable() said yes but start() failed: siren transition effects complete first (steps.start last),
        // then the queued StepsUnavailable tears down the siren and shows the E6 hint.
        assertEquals(
            listOf(
                "siren.start(0.5)",
                "overlay.show(${OverlayModel.Siren(3, 3)})",
                "steps.start",
                "siren.stop",
                "steps.stop",
                "vibrate.cancel",
                "overlay.hide",
                "overlay.show(${OverlayModel.StepsUnavailableHint})",
            ),
            log,
        )
        assertEquals(AlertState.Idle, c.snapshot.state)
        assertTrue(c.snapshot.rearmRequired)
        assertTrue(emergency.records.isEmpty()) // E6: not counted as emergency
    }

    @Test
    fun stepsUnavailable_rearmRequiredUntilShortsGone() {
        steps.available = false
        c.dispatch(AlertEvent.ShortsVisible)
        timer.fire()
        log.clear()
        c.dispatch(AlertEvent.ShortsVisible)
        assertTrue(log.isEmpty())
        c.dispatch(AlertEvent.ShortsGone)
        c.dispatch(AlertEvent.ShortsVisible)
        assertEquals(AlertState.Warning(1_003_000L), c.snapshot.state)
    }

    @Test
    fun eventDispatchedFromInsideEffect_isNotReducedReentrantly() {
        // An overlay that taps emergency synchronously inside show() must not run a nested reduce.
        val tapping = object : OverlayPort {
            override fun show(model: OverlayModel, onEmergencyTap: () -> Unit) {
                log += "show($model)"
                if (model is OverlayModel.Siren) onEmergencyTap()
            }
            override fun hide() { log += "hide" }
        }
        val ctl = AlertController(vibration, siren, tapping, steps, timer, emergency, env, { cfg })
        ctl.dispatch(AlertEvent.ShortsVisible)
        log.clear()
        timer.fire()
        // steps.start (last effect of the Siren transition) happens before the queued EmergencyUnlock stops it.
        assertEquals(
            listOf(
                "siren.start(0.5)",
                "show(${OverlayModel.Siren(3, 3)})",
                "steps.start",
                "siren.stop",
                "steps.stop",
                "vibrate.cancel",
                "hide",
                "emergency.record(1000000)",
            ),
            log,
        )
        assertEquals(AlertState.Idle, ctl.snapshot.state)
    }

    // ---- Attempt 2: AlertEnv.stepsAvailable = steps.isAvailable() (E6 contract change) ----

    @Test
    fun stepsNotAvailable_warningElapsedShowsHint_neverStartsSirenOrSteps() {
        steps.preCheck = false
        c.dispatch(AlertEvent.ShortsVisible)
        assertEquals(AlertState.Warning(1_003_000L), c.snapshot.state)
        log.clear()
        timer.fire()
        assertFalse(log.any { it.startsWith("siren.start") })
        assertFalse(log.contains("steps.start"))
        assertEquals("overlay.show(${OverlayModel.StepsUnavailableHint})", log.last())
        assertEquals(OverlayModel.StepsUnavailableHint, overlay.shown)
        assertFalse(siren.playing)
        assertEquals(AlertState.Idle, c.snapshot.state)
        assertTrue(c.snapshot.rearmRequired)
        assertTrue(emergency.records.isEmpty()) // E6: not counted as emergency
    }

    @Test
    fun stepsNotAvailable_hintOverlayCallbackDoesNotRecordEmergency() {
        steps.preCheck = false
        c.dispatch(AlertEvent.ShortsVisible)
        timer.fire()
        val tap = overlay.onTap
        assertNotNull(tap) // show() is always called with a lambda...
        log.clear()
        tap!!()
        // ...but invoking it from Idle is a no-op: nothing recorded, no siren, no port calls.
        assertTrue(log.isEmpty())
        assertTrue(emergency.records.isEmpty())
        assertEquals(AlertState.Idle, c.snapshot.state)
    }

    @Test
    fun stepsNotAvailable_strictMode_showsHintInsteadOfSiren() {
        toSiren()
        overlay.onTap!!() // emergency -> strict window
        c.dispatch(AlertEvent.ShortsGone)
        steps.preCheck = false
        log.clear()
        c.dispatch(AlertEvent.ShortsVisible)
        assertEquals(listOf("vibrate(3)", "overlay.show(${OverlayModel.StepsUnavailableHint})"), log)
        assertFalse(siren.playing)
    }

    @Test
    fun stepsAvailability_isSampledPerEvent() {
        steps.preCheck = false
        c.dispatch(AlertEvent.ShortsVisible)
        steps.preCheck = true // permission granted during the warning
        timer.fire()
        assertEquals(AlertState.Siren(3), c.snapshot.state)
        assertTrue(siren.playing)
    }

    // ---- AC3 ----

    @Test
    fun emergencyTap_recordsOnceStopsSirenAndEntersStrictMode() {
        toSiren()
        val tap = overlay.onTap
        assertNotNull(tap)
        tap!!()
        assertEquals(
            listOf("siren.stop", "steps.stop", "vibrate.cancel", "overlay.hide", "emergency.record(1000000)"),
            log,
        )
        assertEquals(listOf(1_000_000L), emergency.records)
        assertEquals(AlertState.Idle, c.snapshot.state)
        assertFalse(siren.playing)
        assertTrue(c.snapshot.rearmRequired)
        assertEquals(1_000_000L + cfg.strictWindowMs, c.snapshot.strictUntilMs)

        // Second tap on a stale callback: Idle ignores it -> still recorded only once.
        tap()
        assertEquals(1, emergency.records.size)
    }

    @Test
    fun emergencyTap_afterLimit_isRejectedAndSirenContinues() {
        emergency.records += listOf(1L, 2L, 3L)
        toSiren()
        assertEquals(OverlayModel.Siren(3, 0), overlay.shown)
        overlay.onTap!!()
        assertTrue(log.isEmpty())
        assertEquals(AlertState.Siren(3), c.snapshot.state)
        assertTrue(siren.playing)
        assertEquals(3, emergency.records.size)
    }

    @Test
    fun strictMode_afterEmergency_skipsWarning() {
        toSiren()
        overlay.onTap!!()
        c.dispatch(AlertEvent.ShortsGone)
        env.now += 60_000L
        log.clear()
        c.dispatch(AlertEvent.ShortsVisible)
        assertEquals(
            listOf("vibrate(3)", "siren.start(0.5)", "overlay.show(${OverlayModel.Siren(3, 2)})", "steps.start"),
            log,
        )
    }

    // ---- AC4 ----

    @Test
    fun onCallEnded_whileShortsStillVisible_retriggersDetection() {
        toSiren()
        c.dispatch(AlertEvent.CallStarted)
        assertEquals(AlertState.Idle, c.snapshot.state)
        assertFalse(siren.playing)
        assertTrue(c.snapshot.shortsVisible)
        log.clear()
        c.onCallEnded()
        assertEquals(AlertState.Warning(1_003_000L), c.snapshot.state)
        assertEquals("vibrate(3)", log.first())
    }

    @Test
    fun onCallEnded_whenShortsNotVisible_doesNothing() {
        c.dispatch(AlertEvent.CallStarted)
        c.onCallEnded()
        assertTrue(log.isEmpty())
        assertEquals(AlertState.Idle, c.snapshot.state)
    }

    // ---- AC5 ----

    @Test
    fun shutdown_fromSiren_stopsEverything() {
        toSiren()
        c.shutdown()
        assertEquals(listOf("siren.stop", "steps.stop", "vibrate.cancel", "overlay.hide"), log)
        assertEquals(AlertState.Idle, c.snapshot.state)
        assertFalse(c.snapshot.shortsVisible)
        assertFalse(siren.playing)
        assertNull(overlay.shown)
        assertNull(steps.onStep)
    }

    @Test
    fun shutdown_fromWarning_cancelsTimer() {
        c.dispatch(AlertEvent.ShortsVisible)
        log.clear()
        c.shutdown()
        assertEquals(listOf("timer.cancel", "vibrate.cancel", "overlay.hide"), log)
        assertNull(timer.pending)
    }

    // ---- §6.5: a throwing port must not skip later effects ----

    @Test
    fun throwingPort_isReportedAndLaterEffectsStillRun() {
        val errors = ArrayList<Throwable>()
        val throwingOverlay = object : OverlayPort {
            override fun show(model: OverlayModel, onEmergencyTap: () -> Unit) {
                log += "show($model)"; throw IllegalStateException("show")
            }
            override fun hide() { log += "hide"; throw IllegalStateException("hide") }
        }
        val ctl = AlertController(vibration, siren, throwingOverlay, steps, timer, emergency, env, { cfg }) {
            errors += it
        }
        ctl.dispatch(AlertEvent.ShortsVisible)
        // show threw, but the warning timer is still scheduled.
        assertEquals(listOf("vibrate(3)", "show(${OverlayModel.Warning(3)})", "timer.schedule(3000)"), log)
        timer.fire()
        assertTrue(siren.playing)
        assertNotNull(steps.onStep) // StartSteps ran after the throwing ShowOverlay
        log.clear()
        ctl.shutdown()
        // hide threw, but nothing after it was skipped; StopSiren/StopSteps ran.
        assertEquals(listOf("siren.stop", "steps.stop", "vibrate.cancel", "hide"), log)
        assertFalse(siren.playing)
        assertNull(steps.onStep)
        assertEquals(AlertState.Idle, ctl.snapshot.state)
        assertEquals(3, errors.size)
    }

    @Test
    fun throwingStopSiren_stillStopsStepsAndHidesOverlay() {
        val errors = ArrayList<Throwable>()
        val badSiren = object : SirenPort {
            override fun start(volume: Float) { log += "siren.start" }
            override fun stop() { log += "siren.stop"; throw RuntimeException("stop") }
        }
        val ctl = AlertController(vibration, badSiren, overlay, steps, timer, emergency, env, { cfg }) {
            errors += it
        }
        ctl.dispatch(AlertEvent.ShortsVisible)
        timer.fire()
        log.clear()
        ctl.shutdown()
        assertEquals(listOf("siren.stop", "steps.stop", "vibrate.cancel", "overlay.hide"), log)
        assertEquals(1, errors.size)
        assertEquals("stop", errors[0].message)
        // Controller remains usable afterwards.
        ctl.dispatch(AlertEvent.ShortsVisible)
        assertEquals(AlertState.Warning(1_003_000L), ctl.snapshot.state)
    }
}
