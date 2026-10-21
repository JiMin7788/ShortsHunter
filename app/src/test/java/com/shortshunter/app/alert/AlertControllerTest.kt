package com.shortshunter.app.alert

import com.shortshunter.app.detect.ServiceStatus
import com.shortshunter.app.stats.StatsDelta
import com.shortshunter.app.stats.StatsTracker
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.time.LocalDateTime
import java.time.ZoneOffset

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
        override fun progress(stepsRemaining: Int, totalSteps: Int) { log += "siren.progress($stepsRemaining/$totalSteps)" }
        override fun playUnlock(volume: Float) { log += "siren.unlock($volume)" }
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
        /** Fail-closed like EmergencyLogRepository before its load: usedToday() = Int.MAX_VALUE. */
        var locked = false
        override fun usedToday(nowMs: Long): Int = if (locked) Int.MAX_VALUE else records.size
        override fun record(atMs: Long) { records += atMs; log += "emergency.record($atMs)" }
    }

    private class FakeEnv : EnvPort {
        var now = 1_000_000L
        var sleep = false
        var call = false
        /** Added to [now] after every nowMs() call; non-zero proves the controller samples the clock once per event. */
        var tick = 0L
        /** Result of allowanceLeftMs(); computed per call when [allowanceFn] is set. */
        var allowance = 0L
        var allowanceFn: ((Long) -> Long)? = null
        /** nowMs arguments received by inSleepWindow() / allowanceLeftMs(). */
        val sleepAsked = ArrayList<Long>()
        val allowanceAsked = ArrayList<Long>()
        override fun nowMs(): Long = now.also { now += tick }
        override fun inSleepWindow(nowMs: Long): Boolean = sleep.also { sleepAsked += nowMs }
        override fun inCall(): Boolean = call
        override fun allowanceLeftMs(nowMs: Long): Long {
            allowanceAsked += nowMs
            return allowanceFn?.invoke(nowMs) ?: allowance
        }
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

    @After
    fun tearDown() {
        ServiceStatus.publish(AlertState.Idle) // process-wide object: leave it as the service does after teardown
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
        assertEquals(listOf("siren.stop", "steps.stop", "vibrate.cancel", "overlay.hide", "siren.unlock(0.5)"), log)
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
        val ctl = AlertController(
            vibration, siren, throwingOverlay, steps, timer, emergency, env, { cfg },
            onError = { errors += it },
        )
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
        val ctl = AlertController(
            vibration, badSiren, overlay, steps, timer, emergency, env, { cfg },
            onError = { errors += it },
        )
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

    // ---- M16 (v2): onTransition observer, free-time effects, ServiceStatus mirroring ----

    /** One onTransition call. */
    private data class Rec(val prev: AlertSnapshot, val event: AlertEvent, val next: AlertSnapshot, val now: Long)

    /** Controller on the shared fakes with [observer] as onTransition; onError collects into [errors]. */
    private fun observed(
        errors: MutableList<Throwable> = ArrayList(),
        observer: (AlertSnapshot, AlertEvent, AlertSnapshot, Long) -> Unit,
    ): AlertController = AlertController(
        vibration, siren, overlay, steps, timer, emergency, env, { cfg },
        onError = { errors += it },
        onTransition = observer,
    )

    /** Controller whose observer appends to [recs] and logs "transition(<event>)" into the shared port log. */
    private fun recorder(recs: MutableList<Rec>): AlertController = observed { p, e, n, now ->
        recs += Rec(p, e, n, now)
        log += "transition($e)"
    }

    @Test
    fun m16ac1_onTransitionCalledOncePerEvent_withPrevEventNextNow_inOrder() {
        val recs = ArrayList<Rec>()
        val ctl = recorder(recs)
        ctl.dispatch(AlertEvent.Step) // no-op in Idle: still reduced, so still observed once
        env.now = 1_001_000L
        ctl.dispatch(AlertEvent.ShortsVisible)
        env.now = 1_004_000L
        timer.fire()
        env.now = 1_005_000L
        steps.onStep!!()

        val idle = AlertSnapshot()
        val warning = AlertSnapshot(state = AlertState.Warning(1_004_000L), shortsVisible = true)
        val siren3 = warning.copy(state = AlertState.Siren(3))
        val siren2 = warning.copy(state = AlertState.Siren(2))
        assertEquals(
            listOf(
                Rec(idle, AlertEvent.Step, idle, 1_000_000L),
                Rec(idle, AlertEvent.ShortsVisible, warning, 1_001_000L),
                Rec(warning, AlertEvent.WarningElapsed, siren3, 1_004_000L),
                Rec(siren3, AlertEvent.Step, siren2, 1_005_000L),
            ),
            recs,
        )
        assertEquals(siren2, ctl.snapshot)
    }

    @Test
    fun m16ac1_onTransitionRunsAfterSnapshotUpdate_beforeEffects() {
        lateinit var ctl: AlertController
        val snapshotIsNext = ArrayList<Boolean>()
        ctl = observed { _, e, n, _ ->
            snapshotIsNext += (ctl.snapshot == n)
            log += "transition($e)"
        }
        ctl.dispatch(AlertEvent.ShortsVisible)
        assertEquals(
            listOf(
                "transition(${AlertEvent.ShortsVisible})",
                "vibrate(3)",
                "overlay.show(${OverlayModel.Warning(3)})",
                "timer.schedule(3000)",
            ),
            log,
        )
        log.clear()
        timer.fire()
        assertEquals(
            listOf(
                "transition(${AlertEvent.WarningElapsed})",
                "siren.start(0.5)",
                "overlay.show(${OverlayModel.Siren(3, 3)})",
                "steps.start",
            ),
            log,
        )
        assertEquals(listOf(true, true), snapshotIsNext)
    }

    @Test
    fun m16ac1_onTransitionGetsTheSameNowAsAlertEnv_clockSampledOncePerEvent() {
        env.tick = 7L // every nowMs() call moves the clock, so a second call per event would give another value
        val recs = ArrayList<Rec>()
        val ctl = recorder(recs)
        ctl.dispatch(AlertEvent.ShortsVisible)
        val now = recs.single().now
        assertEquals(1_000_000L, now)
        assertEquals(1_000_007L, env.now) // nowMs() called exactly once
        assertEquals(AlertState.Warning(now + 3_000L), ctl.snapshot.state) // AlertEnv.nowMs seen by the reducer
        assertEquals(listOf(now), env.sleepAsked)
        assertEquals(listOf(now), env.allowanceAsked)
    }

    @Test
    fun m16ac1_reentrantEventsObservedInOrder_afterTheCurrentEffects() {
        steps.available = false // StartSteps fails -> StepsUnavailable is queued from inside the effect
        val recs = ArrayList<Rec>()
        val ctl = recorder(recs)
        ctl.dispatch(AlertEvent.ShortsVisible)
        recs.clear()
        log.clear()
        timer.fire()
        assertEquals(listOf(AlertEvent.WarningElapsed, AlertEvent.StepsUnavailable), recs.map { it.event })
        assertEquals(AlertState.Siren(3), recs[0].next.state)
        assertEquals(recs[0].next, recs[1].prev)
        assertEquals(AlertState.Idle, recs[1].next.state)
        assertEquals(
            listOf(
                "transition(${AlertEvent.WarningElapsed})",
                "siren.start(0.5)",
                "overlay.show(${OverlayModel.Siren(3, 3)})",
                "steps.start",
                "transition(${AlertEvent.StepsUnavailable})",
                "siren.stop",
                "steps.stop",
                "vibrate.cancel",
                "overlay.hide",
                "overlay.show(${OverlayModel.StepsUnavailableHint})",
            ),
            log,
        )
    }

    @Test
    fun m16ac1_throwingObserver_goesToOnError_effectsStillApplied() {
        val errors = ArrayList<Throwable>()
        val ctl = observed(errors) { _, e, _, _ ->
            log += "transition($e)"
            throw IllegalStateException("observer")
        }
        ctl.dispatch(AlertEvent.ShortsVisible)
        assertEquals(
            listOf(
                "transition(${AlertEvent.ShortsVisible})",
                "vibrate(3)",
                "overlay.show(${OverlayModel.Warning(3)})",
                "timer.schedule(3000)",
            ),
            log,
        )
        assertEquals(AlertState.Warning(1_003_000L), ctl.snapshot.state)
        timer.fire()
        assertTrue(siren.playing)
        assertNotNull(steps.onStep)
        ctl.shutdown()
        assertFalse(siren.playing)
        assertNull(steps.onStep)
        assertNull(overlay.shown)
        assertEquals(AlertState.Idle, ctl.snapshot.state)
        assertEquals(3, errors.size)
        assertTrue(errors.all { it.message == "observer" })
    }

    @Test
    fun m16ac2_freeTimeFlow_idleAllowedWarningSiren_viaAllowanceTimer() {
        val recs = ArrayList<Rec>()
        val ctl = recorder(recs)
        env.allowance = 90_000L
        ctl.dispatch(AlertEvent.ShortsVisible)
        assertEquals(
            listOf(
                "transition(${AlertEvent.ShortsVisible})",
                "overlay.show(${OverlayModel.AllowanceInfo(2)})",
                "timer.schedule(90000)",
            ),
            log,
        )
        assertEquals(AlertState.Allowed(1_090_000L), ctl.snapshot.state)
        assertEquals(90_000L, timer.delay)

        // Free time used up while watching: the scheduled action dispatches AllowanceElapsed -> normal warning.
        env.now = 1_090_000L
        env.allowance = 0L
        log.clear()
        timer.fire()
        assertEquals(AlertEvent.AllowanceElapsed, recs.last().event)
        assertEquals(
            listOf(
                "transition(${AlertEvent.AllowanceElapsed})",
                "vibrate(3)",
                "overlay.show(${OverlayModel.Warning(3)})",
                "timer.schedule(3000)",
            ),
            log,
        )
        assertEquals(AlertState.Warning(1_093_000L), ctl.snapshot.state)

        env.now = 1_093_000L
        timer.fire()
        assertEquals(AlertState.Siren(3), ctl.snapshot.state)
        assertTrue(siren.playing)
        assertEquals(
            listOf(AlertEvent.ShortsVisible, AlertEvent.AllowanceElapsed, AlertEvent.WarningElapsed),
            recs.map { it.event },
        )
    }

    @Test
    fun m16ac2_cancelAllowanceEnd_onShortsGoneAndShutdown_cancelsTimer() {
        env.allowance = 60_000L
        c.dispatch(AlertEvent.ShortsVisible)
        assertNotNull(timer.pending)
        log.clear()
        c.dispatch(AlertEvent.ShortsGone)
        assertEquals(listOf("timer.cancel", "overlay.hide"), log)
        assertNull(timer.pending)
        assertEquals(AlertState.Idle, c.snapshot.state)

        c.dispatch(AlertEvent.ShortsVisible)
        assertNotNull(timer.pending)
        log.clear()
        c.shutdown()
        assertEquals(listOf("timer.cancel", "overlay.hide"), log)
        assertNull(timer.pending)
        assertEquals(AlertState.Idle, c.snapshot.state)
    }

    @Test
    fun m16ac2_allowanceLeftMs_sampledPerEvent_reachesAlertEnv() {
        c.dispatch(AlertEvent.ShortsVisible) // 0 = off or used up -> normal warning
        assertEquals(AlertState.Warning(1_003_000L), c.snapshot.state)
        c.dispatch(AlertEvent.ShortsGone)
        env.allowance = 1L
        log.clear()
        c.dispatch(AlertEvent.ShortsVisible)
        assertEquals(listOf("overlay.show(${OverlayModel.AllowanceInfo(1)})", "timer.schedule(1)"), log)
        assertEquals(AlertState.Allowed(1_000_001L), c.snapshot.state)
        assertEquals(listOf(1_000_000L, 1_000_000L, 1_000_000L), env.allowanceAsked) // once per event, event's now
    }

    @Test
    fun m16_statsTrackerAsObserver_freeTimeSpentAcrossSessions_thenWarning() {
        val tracker = StatsTracker { ZoneOffset.UTC }
        val deltas = ArrayList<StatsDelta>()
        val ctl = observed { p, e, n, now -> deltas += tracker.onTransition(p, e, n, now) }
        // Same formula as the service's EnvPort, with the repository's today row = the recorded deltas (1 min free).
        env.allowanceFn = { now -> maxOf(0L, 60_000L - (deltas.sumOf { it.watchMs } + tracker.openSessionMs(now))) }
        val t0 = env.now

        ctl.dispatch(AlertEvent.ShortsVisible)
        assertEquals(AlertState.Allowed(t0 + 60_000L), ctl.snapshot.state)
        env.now = t0 + 20_000L
        ctl.dispatch(AlertEvent.ShortsGone) // 20 s watched
        env.now = t0 + 30_000L
        log.clear()
        ctl.dispatch(AlertEvent.ShortsVisible) // new session: 40 s of free time left
        assertEquals(listOf("overlay.show(${OverlayModel.AllowanceInfo(1)})", "timer.schedule(40000)"), log)
        assertEquals(AlertState.Allowed(t0 + 70_000L), ctl.snapshot.state)

        env.now = t0 + 70_000L
        timer.fire() // AllowanceElapsed
        assertEquals(AlertState.Warning(t0 + 73_000L), ctl.snapshot.state)
        env.now = t0 + 73_000L
        timer.fire()
        assertEquals(AlertState.Siren(3), ctl.snapshot.state)
        env.now = t0 + 80_000L
        val onStep = steps.onStep!!
        repeat(3) { onStep() } // D3 re-detect: the open session counts, so no free time is left -> warning
        assertEquals(AlertState.Warning(t0 + 83_000L), ctl.snapshot.state)
        env.now = t0 + 90_000L
        ctl.shutdown() // ScreenOff closes the open visible period

        assertEquals(2, deltas.sumOf { it.sessions })
        assertEquals(1, deltas.sumOf { it.sirens })
        assertEquals(3, deltas.sumOf { it.stepsWalked })
        assertEquals(0, deltas.sumOf { it.resisted })
        assertEquals(20_000L + 60_000L, deltas.sumOf { it.watchMs })
        assertEquals(0L, tracker.openSessionMs(env.now))
        assertTrue(tracker.flush(env.now).isEmpty()) // nothing left for the service's teardown flush
    }

    @Test
    fun m16ac7_serviceStatusMirrorsSnapshotAfterEveryEvent_andIsIdleAfterShutdown() {
        assertEquals(AlertState.Idle, ServiceStatus.alert.value) // not connected yet
        val published = ArrayList<AlertState>()
        // The service's observer: publish next.state (stats recording omitted here).
        val ctl = observed { _, _, n, _ ->
            ServiceStatus.publish(n.state)
            published += ServiceStatus.alert.value
        }
        ctl.dispatch(AlertEvent.ShortsVisible)
        assertEquals(ctl.snapshot.state, ServiceStatus.alert.value)
        assertEquals(AlertState.Warning(1_003_000L), ServiceStatus.alert.value)
        timer.fire()
        assertEquals(AlertState.Siren(3), ServiceStatus.alert.value)
        steps.onStep!!()
        assertEquals(AlertState.Siren(2), ServiceStatus.alert.value)
        assertEquals(ctl.snapshot.state, ServiceStatus.alert.value)
        ctl.shutdown()
        assertEquals(AlertState.Idle, ServiceStatus.alert.value)

        // Re-entrant events (StepsUnavailable queued by a failing StartSteps) are mirrored too, in order.
        steps.available = false
        published.clear()
        ctl.dispatch(AlertEvent.ShortsVisible)
        timer.fire()
        assertEquals(
            listOf(AlertState.Warning(1_003_000L), AlertState.Siren(3), AlertState.Idle),
            published,
        )
        assertEquals(ctl.snapshot.state, ServiceStatus.alert.value)
        assertEquals(AlertState.Idle, ServiceStatus.alert.value)
    }

    // ==== FIX1 ====

    // ---- L-A1 (controller level): emergency on Shorts -> ScreenOff -> Shorts again without ShortsGone alerts ----

    @Test
    fun fix1_lA1_emergencyThenScreenOff_shortsAgainWithoutShortsGone_strictSiren() {
        toSiren()
        overlay.onTap!!() // emergency while still on Shorts: rearm + strict 30 min
        assertTrue(c.snapshot.rearmRequired)
        c.dispatch(AlertEvent.ScreenOff)
        assertFalse(c.snapshot.rearmRequired)
        env.now += 5 * 60_000L
        log.clear()
        c.dispatch(AlertEvent.ShortsVisible) // the service sends no ShortsGone after a screen off
        assertEquals(
            listOf("vibrate(3)", "siren.start(0.5)", "overlay.show(${OverlayModel.Siren(3, 2)})", "steps.start"),
            log,
        )
        assertEquals(AlertState.Siren(3), c.snapshot.state)
    }

    // ---- A11: strict window seeded from the persisted emergency log ----

    @Test
    fun fix1_a11_seedStrictWindow_fromLatestUnlock_nextDetectionGoesStraightToSiren() {
        val lastUnlock = env.now - 10 * 60_000L // logged 10 min ago by a previous connection
        emergency.records += lastUnlock
        c.seedStrictWindow(lastUnlock)
        assertEquals(lastUnlock + cfg.strictWindowMs, c.snapshot.strictUntilMs)
        assertTrue(log.isEmpty()) // no effects
        c.dispatch(AlertEvent.ShortsVisible)
        assertEquals(
            listOf("vibrate(3)", "siren.start(0.5)", "overlay.show(${OverlayModel.Siren(3, 2)})", "steps.start"),
            log,
        )
    }

    @Test
    fun fix1_a11_seedStrictWindow_expiredOrNone_normalWarning() {
        c.seedStrictWindow(null)
        assertEquals(0L, c.snapshot.strictUntilMs)
        c.seedStrictWindow(env.now - cfg.strictWindowMs) // window ends exactly now
        c.dispatch(AlertEvent.ShortsVisible)
        assertEquals(AlertState.Warning(1_003_000L), c.snapshot.state)
    }

    @Test
    fun fix1_a11_seedStrictWindow_neverShortensAndIsBoundedToOneWindowFromNow() {
        toSiren()
        overlay.onTap!!() // in-memory strict window: now + 30 min
        val inMemory = c.snapshot.strictUntilMs
        c.seedStrictWindow(env.now - 20 * 60_000L) // older log entry
        assertEquals(inMemory, c.snapshot.strictUntilMs)

        val fresh = AlertController(vibration, siren, overlay, steps, timer, emergency, env, { cfg })
        fresh.seedStrictWindow(env.now + 24 * 60 * 60_000L) // entry in the future (clock moved back)
        assertEquals(env.now + cfg.strictWindowMs, fresh.snapshot.strictUntilMs)
    }

    @Test
    fun fix1_a11_seedStrictWindow_isNotAnEvent() {
        val recs = ArrayList<Rec>()
        val ctl = recorder(recs)
        ctl.seedStrictWindow(env.now)
        assertTrue(recs.isEmpty())
        assertEquals(AlertState.Idle, ctl.snapshot.state)
        assertFalse(ctl.snapshot.shortsVisible)
    }

    // ---- A16: Siren card re-rendered once the emergency log has loaded ----

    @Test
    fun fix1_a16_refreshOverlay_duringSiren_showsRealEmergencyCount_andTapWorks() {
        emergency.locked = true // cold start: log not loaded yet
        toSiren()
        assertEquals(OverlayModel.Siren(3, 0), overlay.shown) // fail-closed: no unlocks left shown
        steps.onStep!!()
        emergency.records += 1L // one unlock today in the stored history
        emergency.locked = false // log loaded
        log.clear()
        c.refreshOverlay()
        assertEquals(listOf("overlay.show(${OverlayModel.Siren(2, 2)})"), log)
        assertEquals(AlertState.Siren(2), c.snapshot.state) // snapshot untouched
        log.clear()
        overlay.onTap!!() // the refreshed card's emergency button works
        assertEquals(AlertState.Idle, c.snapshot.state)
        assertTrue(log.contains("emergency.record(1000000)"))
    }

    @Test
    fun fix1_a16_refreshOverlay_outsideSiren_isNoOp_andNeverObserved() {
        val recs = ArrayList<Rec>()
        val ctl = recorder(recs)
        ctl.refreshOverlay() // Idle
        ctl.dispatch(AlertEvent.ShortsVisible) // Warning
        recs.clear()
        log.clear()
        ctl.refreshOverlay()
        env.sleep = true
        ctl.dispatch(AlertEvent.ShortsGone)
        ctl.dispatch(AlertEvent.ShortsVisible) // SleepAlert
        log.clear()
        recs.clear()
        ctl.refreshOverlay()
        assertTrue(log.isEmpty())
        assertTrue(recs.isEmpty())
    }

    @Test
    fun fix1_a16_refreshOverlay_throwingOverlay_goesToOnError() {
        val errors = ArrayList<Throwable>()
        var shows = 0
        val throwing = object : OverlayPort {
            override fun show(model: OverlayModel, onEmergencyTap: () -> Unit) {
                if (++shows > 1) throw IllegalStateException("refresh")
            }
            override fun hide() = Unit
        }
        val ctl = AlertController(
            vibration, siren, throwing, steps, timer, emergency, env, { cfg.copy(warningDelayMs = 0L) },
            onError = { errors += it },
        )
        ctl.dispatch(AlertEvent.ShortsVisible) // straight to siren (1st show)
        ctl.refreshOverlay()
        assertEquals(listOf("refresh"), errors.map { it.message })
        assertEquals(AlertState.Siren(3), ctl.snapshot.state)
    }

    // ---- L-A4 (controller + StatsTracker): Allowed across local midnight honors the new day's free time ----

    @Test
    fun fix1_lA4_allowedAcrossMidnight_reentersAllowedWithNewDaysFreeTime() {
        val utc = ZoneOffset.UTC
        val tracker = StatsTracker { utc }
        val deltas = ArrayList<StatsDelta>()
        val ctl = observed { p, e, n, now -> deltas += tracker.onTransition(p, e, n, now) }
        val dailyMs = 60 * 60_000L
        // The service's formula: today's stored watch time (deltas of today's day) + today's part of the open period.
        env.allowanceFn = { now ->
            val day = LocalDateTime.ofEpochSecond(now / 1000, 0, utc).toLocalDate().toEpochDay()
            val todayWatched = deltas.filter { it.epochDay == day }.sumOf { it.watchMs }
            maxOf(0L, dailyMs - (todayWatched + tracker.openSessionMs(now)))
        }
        val midnight = LocalDateTime.of(2026, 10, 22, 0, 0).toEpochSecond(utc) * 1000
        // Yesterday 40 min were watched already; Shorts opened at 23:50 with 20 min left.
        val yesterday = LocalDateTime.of(2026, 10, 21, 0, 0).toLocalDate().toEpochDay()
        deltas += StatsDelta(epochDay = yesterday, watchMs = 40 * 60_000L)
        env.now = midnight - 10 * 60_000L
        ctl.dispatch(AlertEvent.ShortsVisible)
        assertEquals(AlertState.Allowed(midnight + 10 * 60_000L), ctl.snapshot.state)
        assertEquals(20 * 60_000L, timer.delay)

        env.now = midnight + 10 * 60_000L // 00:10: the timer fires, 10 min of the new day are used
        log.clear()
        timer.fire()
        assertEquals(AlertState.Allowed(midnight + 60 * 60_000L), ctl.snapshot.state)
        assertEquals(
            listOf("overlay.show(${OverlayModel.AllowanceInfo(50)})", "timer.schedule(3000000)"),
            log,
        )
        assertFalse(log.contains("vibrate(3)")) // free time is not shamed

        env.now = midnight + 60 * 60_000L // the new day's free time is used up too -> normal warning
        timer.fire()
        assertEquals(AlertState.Warning(midnight + 60 * 60_000L + 3_000L), ctl.snapshot.state)
    }

    // ---- M19 FS1: sound v1 (D15) ----

    @Test
    fun fs1_eachStepReportsProgressAfterTheCard_lastStepPlaysUnlockAfterTheStop() {
        toSiren()
        c.dispatch(AlertEvent.ShortsGone) // D1: no re-detect after the unlock
        val onStep = steps.onStep!!
        log.clear()
        onStep()
        assertEquals(listOf("overlay.show(${OverlayModel.Siren(2, 3)})", "siren.progress(2/3)"), log)
        log.clear()
        onStep()
        assertEquals(listOf("overlay.show(${OverlayModel.Siren(1, 3)})", "siren.progress(1/3)"), log)
        log.clear()
        onStep()
        assertEquals(listOf("siren.stop", "steps.stop", "vibrate.cancel", "overlay.hide", "siren.unlock(0.5)"), log)
    }

    @Test
    fun fs1_d3RedetectRunsAfterTheUnlockSound() {
        toSiren()
        val onStep = steps.onStep!!
        repeat(2) { onStep() }
        log.clear()
        onStep()
        assertEquals(
            listOf(
                "siren.stop", "steps.stop", "vibrate.cancel", "overlay.hide", "siren.unlock(0.5)",
                "vibrate(3)", "overlay.show(${OverlayModel.Warning(3)})", "timer.schedule(3000)",
            ),
            log,
        )
    }

    @Test
    fun fs1_strictRedetectStartsTheNewSirenAfterTheUnlockSound() {
        // A new siren cuts the fanfare: siren.start must come after siren.unlock.
        c.seedStrictWindow(env.now)
        c.dispatch(AlertEvent.ShortsVisible) // strict: straight to siren
        assertEquals(AlertState.Siren(3), c.snapshot.state)
        val onStep = steps.onStep!!
        repeat(2) { onStep() }
        log.clear()
        onStep()
        assertEquals(AlertState.Siren(3), c.snapshot.state)
        assertTrue(log.indexOf("siren.unlock(0.5)") in 0 until log.indexOf("siren.start(0.5)"))
    }

    @Test
    fun fs1_emergencyScreenOffCallAndStepsUnavailableNeverPlayTheUnlockSound() {
        val exits = listOf<() -> Unit>(
            { overlay.onTap!!() },
            { c.dispatch(AlertEvent.ScreenOff) },
            { c.dispatch(AlertEvent.CallStarted) },
            { env.call = true; steps.onStep!!() }, // the last step walked during a call
            { c.dispatch(AlertEvent.StepsUnavailable) },
        )
        for ((i, exit) in exits.withIndex()) {
            setUp()
            toSiren()
            repeat(2) { steps.onStep!!() }
            log.clear()
            exit()
            assertEquals("exit $i", AlertState.Idle, c.snapshot.state)
            assertTrue("exit $i: $log", log.contains("siren.stop"))
            assertFalse("exit $i: $log", log.any { it.startsWith("siren.unlock") || it.startsWith("siren.progress") })
        }
    }
}
