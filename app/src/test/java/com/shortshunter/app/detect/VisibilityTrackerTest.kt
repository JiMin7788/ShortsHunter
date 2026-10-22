package com.shortshunter.app.detect

import com.shortshunter.app.alert.AlertConfig
import com.shortshunter.app.alert.AlertController
import com.shortshunter.app.alert.AlertEvent
import com.shortshunter.app.alert.AlertEvent.ScreenOff
import com.shortshunter.app.alert.AlertEvent.ShortsGone
import com.shortshunter.app.alert.AlertEvent.ShortsVisible
import com.shortshunter.app.alert.AlertState
import com.shortshunter.app.alert.EmergencyLogPort
import com.shortshunter.app.alert.EnvPort
import com.shortshunter.app.alert.OverlayModel
import com.shortshunter.app.alert.OverlayPort
import com.shortshunter.app.alert.SirenPort
import com.shortshunter.app.alert.StepPort
import com.shortshunter.app.alert.TimerPort
import com.shortshunter.app.alert.VibrationPort
import com.shortshunter.app.stats.StatsDelta
import com.shortshunter.app.stats.StatsTracker
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.ZoneOffset

class VisibilityTrackerTest {

    private val own = "com.shortshunter.app"
    private val main = "com.shortshunter.app.MainActivity"
    private val ime = "com.samsung.android.honeyboard"
    private val youtube = TargetApps.YOUTUBE
    private val launcher = "com.sec.android.app.launcher"
    private val messenger = "com.facebook.orca"
    private val targets = setOf(youtube, TargetApps.INSTAGRAM)

    private class FakeTimer : TimerPort {
        var pending: (() -> Unit)? = null
        var delay = -1L
        var schedules = 0
        override fun schedule(delayMs: Long, action: () -> Unit) {
            pending = action; delay = delayMs; schedules++
        }
        override fun cancel() { pending = null }
        fun fire() {
            val a = pending ?: throw AssertionError("nothing scheduled")
            pending = null
            a()
        }
    }

    /**
     * Screen reporting [windowList] (inspect answers from [targetWindows]); an empty list makes the tracker fall back
     * to the active root [rootPkg], whose classifier answers [shortForm].
     */
    private class FakeScreen : ScreenPort {
        var windowList: List<WindowSnapshot> = emptyList()
        var targetWindows: Map<Int, TargetWindow> = emptyMap()
        var rootPkg: String? = null
        var shortForm = true
        /** Classifications (window-list reads). */
        var reads = 0
        var rootReads = 0
        val classified = ArrayList<String>()
        override fun readWindows(
            decide: (windows: List<WindowSnapshot>, inspect: (index: Int) -> TargetWindow) -> ScreenDecision?,
        ): ScreenDecision? {
            reads++
            return decide(windowList) { i -> targetWindows.getValue(i) }
        }
        override fun readActiveRoot(
            decide: (rootPkg: String?, isShortForm: (pkg: String) -> Boolean) -> ScreenDecision,
        ): ScreenDecision {
            rootReads++
            return decide(rootPkg) { pkg -> classified += pkg; shortForm }
        }
    }

    private val events = ArrayList<AlertEvent>()
    private val throttle = FakeTimer()
    private val checkpoint = FakeTimer()
    private val window = FakeScreen()
    private var checkpoints = 0

    private fun tracker(
        screenOn: Boolean = true,
        dispatch: (AlertEvent) -> Unit = { events += it },
        onCheckpoint: () -> Unit = { checkpoints++ },
    ) = VisibilityTracker(own, main, window, { ime }, throttle, checkpoint, dispatch, onCheckpoint, screenOn)

    /** Settings loaded; the FIX2 L-R4 initial classification (nothing on screen yet) has run and is forgotten. */
    private fun loaded(screenOn: Boolean = true) = tracker(screenOn).apply {
        onSettings(targets)
        if (screenOn) throttle.fire()
        window.reads = 0
        window.rootReads = 0
        throttle.schedules = 0
    }

    /** A content change of target [pkg] in front, then the 300 ms throttle fires. */
    private fun VisibilityTracker.showTarget(shortForm: Boolean = true, pkg: String = youtube) {
        window.rootPkg = pkg
        window.shortForm = shortForm
        assertTrue(onEvent(pkg, isWindowChange = false, className = null))
        throttle.fire()
    }

    // ---- §6.2 / §6.3: throttle + dedup (moved from the service) ----

    @Test
    fun targetEvents_throttledToOneClassification_onlyChangesAreDispatched() {
        val t = loaded()
        window.rootPkg = youtube
        assertTrue(t.onEvent(youtube, isWindowChange = false, className = null))
        assertTrue(t.onEvent(youtube, isWindowChange = true, className = "Shorts"))
        assertEquals(1, throttle.schedules)
        assertEquals(VisibilityTracker.THROTTLE_MS, throttle.delay)
        assertEquals(0, window.reads)
        throttle.fire()
        assertEquals(listOf(youtube), window.classified)
        assertEquals(listOf<AlertEvent>(ShortsVisible), events)
        assertTrue(t.lastVisible)

        t.showTarget() // same result: not dispatched again
        assertEquals(listOf<AlertEvent>(ShortsVisible), events)

        t.showTarget(shortForm = false) // YouTube home: not Shorts any more
        assertEquals(listOf(ShortsVisible, ShortsGone), events)
        assertFalse(t.lastVisible)
    }

    // ---- A6: nothing is detected before the first settings emission ----

    @Test
    fun a6_beforeSettingsLoad_everyEventIsIgnored() {
        val t = tracker()
        window.rootPkg = youtube
        assertFalse(t.onEvent(youtube, isWindowChange = true, className = "Shorts"))
        assertFalse(t.onEvent(youtube, isWindowChange = false, className = null))
        assertFalse(t.onEvent(own, isWindowChange = true, className = main))
        assertFalse(t.onEvent(launcher, isWindowChange = true, className = "Launcher"))
        assertNull(throttle.pending)
        assertEquals(0, window.reads)
        assertTrue(events.isEmpty())

        // Stored settings have YouTube off: the initial classification (L-R4) sees a toggled-off app -> nothing, and
        // its events are no longer target events (no false warning).
        t.onSettings(setOf(TargetApps.INSTAGRAM))
        throttle.fire()
        assertTrue(events.isEmpty())
        assertFalse(t.onEvent(youtube, isWindowChange = false, className = null))
        assertNull(throttle.pending)

        t.onSettings(targets)
        t.showTarget()
        assertEquals(listOf<AlertEvent>(ShortsVisible), events)
    }

    // ---- A3 / E1: screen off ----

    @Test
    fun a3_screenOff_dispatchesScreenOff_forgetsVisibility_cancelsPendingWork() {
        val t = loaded()
        t.showTarget()
        window.rootPkg = youtube // a chat head over Shorts: root still YouTube
        t.onEvent(messenger, isWindowChange = true, className = "ChatHead")
        assertTrue(t.goneCheckPending)
        assertNotNull(throttle.pending)
        assertNotNull(checkpoint.pending)

        t.onScreenOff()
        assertEquals(listOf(ShortsVisible, ScreenOff), events)
        assertFalse(t.lastVisible)
        assertFalse(t.goneCheckPending)
        assertNull(throttle.pending)
        assertNull(checkpoint.pending)
    }

    @Test
    fun a3_whileScreenOff_noEventIsClassified_untilScreenOn() {
        val t = loaded()
        t.onScreenOff()
        events.clear()
        window.rootPkg = youtube // screen lock "None": Shorts is still the active window
        assertFalse(t.onEvent(youtube, isWindowChange = true, className = "Shorts"))
        assertFalse(t.onEvent(youtube, isWindowChange = false, className = null))
        assertFalse(t.onEvent(own, isWindowChange = true, className = main))
        assertFalse(t.onEvent(launcher, isWindowChange = true, className = "Launcher"))
        assertNull(throttle.pending)
        assertEquals(0, window.reads)
        assertTrue(events.isEmpty())

        t.onScreenOn()
        t.showTarget()
        assertEquals(listOf<AlertEvent>(ShortsVisible), events)
    }

    @Test
    fun a3_screenOffAtConnect_ignoresEventsUntilScreenOn() {
        val t = loaded(screenOn = false)
        window.rootPkg = youtube
        assertFalse(t.onEvent(youtube, isWindowChange = false, className = null))
        assertEquals(0, window.reads)
        t.onScreenOn()
        t.showTarget()
        assertEquals(listOf<AlertEvent>(ShortsVisible), events)
    }

    @Test
    fun a3_classificationQueuedBeforeScreenOff_neverEmitsVisible() {
        val t = loaded()
        window.rootPkg = youtube
        t.onEvent(youtube, isWindowChange = false, className = null)
        val stale = throttle.pending!! // e.g. a timer callback already dequeued when the broadcast arrives
        t.onScreenOff()
        events.clear()
        stale()
        assertEquals(0, window.reads)
        assertTrue(events.isEmpty())
        assertFalse(t.lastVisible)
    }

    // ---- GoneFilter decisions through the tracker (M16 §3, L1, L2) ----

    @Test
    fun recheck_whileVisible_otherAppInFront_goneAtOnce() {
        val t = loaded()
        t.showTarget()
        window.rootPkg = launcher
        assertFalse(t.onEvent(launcher, isWindowChange = true, className = "Launcher"))
        assertEquals(listOf(ShortsVisible, ShortsGone), events) // immediate re-check, no 300 ms delay
        assertFalse(t.goneCheckPending)
        assertNull(checkpoint.pending)
        throttle.fire() // follow-up: still Gone, not dispatched twice
        assertEquals(listOf(ShortsVisible, ShortsGone), events)
    }

    @Test
    fun recheck_whileNotVisible_isIgnored_L2() {
        val t = loaded()
        window.rootPkg = launcher
        t.onEvent(launcher, isWindowChange = true, className = "Launcher")
        assertEquals(0, window.reads)
        assertNull(throttle.pending)
        assertFalse(t.goneCheckPending)
        assertTrue(events.isEmpty())
    }

    @Test
    fun recheck_floatingWindow_keepsShorts_followUpWithoutRootMeansGone_L1() {
        val t = loaded()
        t.showTarget()
        window.rootPkg = youtube
        t.onEvent(messenger, isWindowChange = true, className = "ChatHead")
        assertEquals(listOf<AlertEvent>(ShortsVisible), events) // immediate check still sees Shorts
        assertTrue(t.goneCheckPending) // L1: the immediate Classify keeps the re-check open
        window.rootPkg = null
        throttle.fire()
        assertEquals(listOf(ShortsVisible, ShortsGone), events)
        assertFalse(t.goneCheckPending)
    }

    @Test
    fun recheck_floatingWindow_followUpStillShorts_noGone() {
        val t = loaded()
        t.showTarget()
        window.rootPkg = youtube
        t.onEvent(messenger, isWindowChange = true, className = "ChatHead")
        throttle.fire()
        assertEquals(listOf<AlertEvent>(ShortsVisible), events)
        assertFalse(t.goneCheckPending)
        assertTrue(t.lastVisible)
    }

    @Test
    fun ownMainActivity_goneNow_cancelsPendingClassification() {
        val t = loaded()
        t.showTarget()
        t.onEvent(youtube, isWindowChange = false, className = null)
        assertNotNull(throttle.pending)
        val reads = window.reads
        t.onEvent(own, isWindowChange = true, className = main)
        assertEquals(listOf(ShortsVisible, ShortsGone), events)
        assertNull(throttle.pending)
        assertEquals(reads, window.reads) // no classification needed
    }

    @Test
    fun systemUiKeyboardOverlayAndNonWindowEvents_neverMeanGone() {
        val t = loaded()
        t.showTarget()
        val reads = window.reads
        t.onEvent(GoneFilter.SYSTEM_UI, isWindowChange = true, className = "NotificationShade")
        t.onEvent(ime, isWindowChange = true, className = "SoftInputWindow")
        t.onEvent(own, isWindowChange = true, className = "android.widget.FrameLayout") // our overlay window
        t.onEvent(launcher, isWindowChange = false, className = null) // not a window change
        assertEquals(reads, window.reads)
        assertEquals(listOf<AlertEvent>(ShortsVisible), events)
        assertFalse(t.goneCheckPending)
    }

    // ---- L3 checkpoint + teardown ----

    @Test
    fun checkpoint_everyMinuteWhileVisible_stopsWhenGone() {
        val t = loaded()
        t.showTarget()
        assertEquals(VisibilityTracker.CHECKPOINT_MS, checkpoint.delay)
        checkpoint.fire()
        checkpoint.fire()
        assertEquals(2, checkpoints)
        assertNotNull(checkpoint.pending) // rescheduled
        t.showTarget(shortForm = false)
        assertNull(checkpoint.pending)
        assertEquals(2, checkpoints)
    }

    @Test
    fun reset_cancelsEverything_dispatchesNothing() {
        val t = loaded()
        t.showTarget()
        t.onEvent(youtube, isWindowChange = false, className = null)
        t.reset()
        assertEquals(listOf<AlertEvent>(ShortsVisible), events)
        assertNull(throttle.pending)
        assertNull(checkpoint.pending)
        assertFalse(t.lastVisible)
        assertFalse(t.goneCheckPending)
    }

    // ==== Scenarios with the real AlertController + StatsTracker (FIX1 A13) ====

    /** Service-like wiring: tracker -> controller -> ports, stats via onTransition and the checkpoint. */
    private inner class Rig(
        strictWindowMs: Long = 30 * 60_000L,
        /** FZ5: persisted re-arm shared across "connections"; null = not wired. */
        store: FakeRearmStore? = null,
        startNow: Long = 1_000_000L,
        /** Fire the L-R4 initial classification in init. */
        settle: Boolean = true,
        /** Emergency log shared across connections. */
        val records: ArrayList<Long> = ArrayList(),
        var stepsOk: Boolean = true,
        screenOn: Boolean = true,
    ) {
        var now = startNow
        val log = ArrayList<String>()
        var sirenOn = false
        var shown: OverlayModel? = null
        var onTap: (() -> Unit)? = null
        var onStep: (() -> Unit)? = null
        val alertTimer = FakeTimer()
        val rearm: RearmPersistence? = store?.let { RearmPersistence(it) { at -> controller.seedRearm(at) } }
        val stats = StatsTracker { ZoneOffset.UTC }
        val deltas = ArrayList<StatsDelta>()
        val controller: AlertController = AlertController(
            vibration = object : VibrationPort {
                override fun pulse(count: Int) { log += "vibrate" }
                override fun cancel() = Unit
            },
            siren = object : SirenPort {
                override fun start(volume: Float) { sirenOn = true; log += "siren.start" }
                override fun stop() { sirenOn = false }
            },
            overlay = object : OverlayPort {
                override fun show(model: OverlayModel, onEmergencyTap: () -> Unit) {
                    shown = model; onTap = onEmergencyTap
                }
                override fun hide() { shown = null; onTap = null }
            },
            steps = object : StepPort {
                override fun isAvailable(): Boolean = stepsOk
                override fun start(onStep: () -> Unit): Boolean { this@Rig.onStep = onStep; return true }
                override fun stop() { onStep = null }
            },
            timer = alertTimer,
            emergencyLog = object : EmergencyLogPort {
                override fun usedToday(nowMs: Long): Int = records.size
                override fun record(atMs: Long) { records += atMs }
            },
            env = object : EnvPort {
                override fun nowMs(): Long = now
                override fun inSleepWindow(nowMs: Long): Boolean = false
                override fun inCall(): Boolean = false
            },
            config = { AlertConfig(unlockSteps = 3, strictWindowMs = strictWindowMs) },
            onTransition = { p, e, n, at ->
                deltas += stats.onTransition(p, e, n, at)
                rearm?.onTransition(p, n, at)
            },
        )
        val tracker = VisibilityTracker(
            own, main, window, { ime }, throttle, checkpoint, controller::dispatch,
            onCheckpoint = { deltas += stats.checkpoint(now) },
            screenOn = screenOn,
            onFirstClassification = { visible -> rearm?.onFirstClassification(visible) },
        ).apply {
            onSettings(targets)
            if (settle && screenOn) throttle.fire() // L-R4 initial classification
        }

        /** Shorts -> warning -> siren -> emergency unlock while still on Shorts. */
        fun emergencyUnlockOnShorts() {
            tracker.showTarget()
            assertTrue(controller.snapshot.state is AlertState.Warning)
            alertTimer.fire()
            assertTrue(sirenOn)
            onTap!!()
            assertFalse(sirenOn)
            assertTrue(controller.snapshot.rearmRequired)
        }

        /** Screen off, screen on, then other apps (launcher, ShortsHunter): no ShortsGone reaches the controller. */
        fun screenOffThenOtherApps() {
            tracker.onScreenOff()
            now += 60_000L
            tracker.onScreenOn()
            window.rootPkg = launcher
            tracker.onEvent(launcher, isWindowChange = true, className = "Launcher")
            tracker.onEvent(own, isWindowChange = true, className = main)
            assertFalse(tracker.lastVisible)
        }
    }

    @Test
    fun scenario_lA1_emergencyOnShorts_screenOff_otherApps_shortsAgainInStrictWindow_sirenAtOnce() {
        val rig = Rig()
        rig.emergencyUnlockOnShorts()
        rig.screenOffThenOtherApps()
        assertFalse(rig.controller.snapshot.rearmRequired)
        rig.now += 5 * 60_000L // still inside the 30 min strict window
        rig.log.clear()
        rig.tracker.showTarget()
        assertEquals(listOf("vibrate", "siren.start"), rig.log) // strict: no warning
        assertEquals(AlertState.Siren(3), rig.controller.snapshot.state)
        assertEquals(OverlayModel.Siren(3, 2), rig.shown)
    }

    @Test
    fun scenario_lA1_emergencyOnShorts_screenOff_otherApps_shortsHoursLater_warns() {
        val rig = Rig()
        rig.emergencyUnlockOnShorts()
        rig.screenOffThenOtherApps()
        rig.now += 3 * 60 * 60_000L
        rig.log.clear()
        rig.tracker.showTarget()
        assertEquals(listOf("vibrate"), rig.log)
        assertEquals(AlertState.Warning(rig.now + 3_000L), rig.controller.snapshot.state)
    }

    @Test
    fun scenario_a3_screenOffDuringSiren_stopsIt_andShortsEventsWhileOffStartNothing() {
        val rig = Rig()
        rig.tracker.showTarget()
        rig.alertTimer.fire()
        assertTrue(rig.sirenOn)
        rig.tracker.onScreenOff()
        assertFalse(rig.sirenOn)
        assertNull(rig.shown)
        rig.log.clear()
        // No keyguard: TikTok-style content changes keep arriving with the screen off.
        rig.tracker.onEvent(youtube, isWindowChange = false, className = null)
        assertNull(throttle.pending)
        assertTrue(rig.log.isEmpty())
        assertEquals(AlertState.Idle, rig.controller.snapshot.state)
        assertFalse(rig.controller.snapshot.shortsVisible)
    }

    @Test
    fun scenario_checkpointsThenShortsGone_watchTimeCountedOnce() {
        val rig = Rig()
        val t0 = rig.now
        rig.tracker.showTarget()
        rig.now = t0 + 60_000L
        checkpoint.fire()
        rig.now = t0 + 120_000L
        checkpoint.fire()
        rig.now = t0 + 150_000L
        window.rootPkg = launcher
        rig.tracker.onEvent(launcher, isWindowChange = true, className = "Launcher") // swipe home
        assertEquals(150_000L, rig.deltas.sumOf { it.watchMs })
        assertEquals(1, rig.deltas.sumOf { it.sessions })
        assertEquals(1, rig.deltas.sumOf { it.resisted }) // left during the warning
        assertNull(checkpoint.pending)
        assertTrue(rig.stats.flush(rig.now).isEmpty())
    }

    @Test
    fun scenario_checkpointThenScreenOff_watchTimeCountedOnce() {
        val rig = Rig()
        val t0 = rig.now
        rig.tracker.showTarget()
        rig.now = t0 + 60_000L
        checkpoint.fire()
        rig.now = t0 + 90_000L
        rig.tracker.onScreenOff()
        assertEquals(90_000L, rig.deltas.sumOf { it.watchMs })
        assertNull(checkpoint.pending)
        assertTrue(rig.stats.flush(rig.now).isEmpty())
    }

    @Test
    fun scenario_teardownOrder_resetShutdownFlush_watchTimeCountedOnce() {
        val rig = Rig()
        val t0 = rig.now
        rig.tracker.showTarget()
        rig.now = t0 + 60_000L
        checkpoint.fire()
        rig.now = t0 + 100_000L
        // The service's tearDown(): tracker reset, controller shutdown (ScreenOff), then the stats flush.
        rig.tracker.reset()
        rig.controller.shutdown()
        rig.deltas += rig.stats.flush(rig.now)
        assertEquals(100_000L, rig.deltas.sumOf { it.watchMs })
        assertEquals(AlertState.Idle, rig.controller.snapshot.state)
        assertNull(checkpoint.pending)
        assertNull(throttle.pending)
    }

    // ==== FIX2 ====

    private fun app(pkg: String, pip: Boolean = false) =
        WindowSnapshot(pkg, isApplication = true, inPictureInPicture = pip)
    private val chatHead = WindowSnapshot(null, isApplication = false, inPictureInPicture = false)
    private val shortsWindow = TargetWindow(shortForm = true, dialogLike = false)
    private val dialogWindow = TargetWindow(shortForm = false, dialogLike = true)
    /** A PiP player window whose root does not classify (the app hides the Shorts UI in PiP, FIX6 L-P1). */
    private val pipWindow = TargetWindow(shortForm = false, dialogLike = true)

    /** Shorts full screen in the window list. */
    private fun shortsOnScreen() {
        window.windowList = listOf(app(youtube))
        window.targetWindows = mapOf(0 to shortsWindow)
    }

    // ---- L-R4 (B4): one classification once settings are loaded ----

    @Test
    fun b4_firstSettingsLoad_classifiesOnce_shortAlreadyOnScreenIsDetected() {
        val t = tracker()
        shortsOnScreen() // a playing Short emits no event for a minute
        t.onSettings(targets)
        assertEquals(VisibilityTracker.THROTTLE_MS, throttle.delay)
        throttle.fire()
        assertEquals(listOf<AlertEvent>(ShortsVisible), events)
        t.onSettings(setOf(youtube)) // later settings changes do not classify again
        assertNull(throttle.pending)
        assertEquals(1, throttle.schedules)
    }

    @Test
    fun b4_screenOffAtConnect_noInitialClassification() {
        val t = tracker(screenOn = false)
        shortsOnScreen()
        t.onSettings(targets)
        assertNull(throttle.pending)
        assertEquals(0, window.reads)
    }

    // ---- L-R3: window list first, active root only as fallback ----

    @Test
    fun windowList_isUsedWhenReported_activeRootOnlyWhenTheListIsEmpty() {
        val t = loaded()
        shortsOnScreen()
        window.rootPkg = launcher // would mean Gone on the old active-root path
        t.onEvent(youtube, isWindowChange = false, className = null)
        throttle.fire()
        assertEquals(listOf<AlertEvent>(ShortsVisible), events)
        assertEquals(0, window.rootReads)

        window.windowList = emptyList() // no window list (flag unavailable): rootInActiveWindow decides
        t.onEvent(youtube, isWindowChange = false, className = null)
        throttle.fire()
        assertEquals(1, window.rootReads)
        assertEquals(listOf(ShortsVisible, ShortsGone), events)
    }

    @Test
    fun windowList_chatHeadOverShorts_recheckKeepsShorts() {
        val t = loaded()
        shortsOnScreen()
        t.showTarget()
        window.windowList = listOf(chatHead, app(youtube))
        window.targetWindows = mapOf(1 to shortsWindow)
        t.onEvent(messenger, isWindowChange = true, className = "ChatHead")
        throttle.fire()
        assertEquals(listOf<AlertEvent>(ShortsVisible), events)
        assertFalse(t.goneCheckPending)
    }

    // ---- Scenarios with the real controller ----

    @Test
    fun scenario_b1_homeWhileYouTubeAutoPips_keepsWatching_sirenNotReset_closingThePipIsLeaving_LP1() {
        val rig = Rig()
        shortsOnScreen()
        rig.tracker.showTarget()
        val warning = rig.controller.snapshot.state
        assertTrue(warning is AlertState.Warning)
        // HOME: the Short moves into a PiP window over the launcher (Shorts UI hidden in PiP); the launcher's window
        // change re-checks. The PiP window is inspected (enabled target) and keeps the last result (L-P1).
        window.windowList = listOf(app(youtube, pip = true), app(launcher))
        window.targetWindows = mapOf(0 to pipWindow)
        rig.tracker.onEvent(launcher, isWindowChange = true, className = "Launcher")
        throttle.fire() // the RECHECK follow-up: still Keep
        assertEquals(warning, rig.controller.snapshot.state) // same deadline: the warning was not restarted
        assertEquals(youtube, rig.tracker.shortsPkg) // L-P3: the PiP is the package that last classified
        assertTrue(rig.tracker.lastVisible)
        assertFalse(rig.tracker.goneCheckPending)
        assertEquals(0, rig.deltas.sumOf { it.resisted })
        // The warning runs out while the Short plays in PiP: siren.
        rig.alertTimer.fire()
        assertTrue(rig.sirenOn)
        // The PiP player keeps emitting YouTube events: still watching, the siren path is not reset.
        rig.log.clear()
        rig.tracker.onEvent(youtube, isWindowChange = false, className = null)
        throttle.fire()
        assertTrue(rig.sirenOn)
        assertTrue(rig.log.isEmpty())
        assertTrue(rig.controller.snapshot.state is AlertState.Siren)
        // Closing the PiP: only a windows-changed event (no other app's window-state change, L-P2).
        window.windowList = listOf(app(launcher))
        window.targetWindows = emptyMap()
        rig.tracker.onWindowsChanged()
        assertTrue(rig.controller.snapshot.shortsVisible) // throttled: decided after 300 ms
        throttle.fire()
        assertFalse(rig.controller.snapshot.shortsVisible) // ShortsGone reached the controller
        assertFalse(rig.tracker.lastVisible)
        assertNull(checkpoint.pending) // watch period closed
        assertEquals(1, rig.deltas.sumOf { it.sessions })
        assertTrue(rig.sirenOn) // D1 (stopSirenOnExit off): the siren continues until the steps are walked
    }

    @Test
    fun scenario_pipShortClosedDuringTheWarning_isLeaving_resistedCounted_LP2() {
        val rig = Rig()
        shortsOnScreen()
        rig.tracker.showTarget()
        window.windowList = listOf(app(youtube, pip = true), app(launcher))
        window.targetWindows = mapOf(0 to pipWindow)
        rig.tracker.onEvent(launcher, isWindowChange = true, className = "Launcher")
        throttle.fire()
        assertTrue(rig.controller.snapshot.state is AlertState.Warning)
        window.windowList = listOf(app(launcher))
        window.targetWindows = emptyMap()
        rig.tracker.onWindowsChanged()
        throttle.fire()
        assertEquals(AlertState.Idle, rig.controller.snapshot.state)
        assertNull(rig.alertTimer.pending) // no warning deadline left
        assertNull(rig.shown)
        assertEquals(1, rig.deltas.sumOf { it.resisted })
    }

    @Test
    fun scenario_longVideoInPip_staysNotVisible_LP1() {
        val rig = Rig()
        // A long video on YouTube's watch page (full size, not Shorts).
        window.windowList = listOf(app(youtube))
        window.targetWindows = mapOf(0 to TargetWindow(shortForm = false, dialogLike = false))
        rig.tracker.showTarget(shortForm = false)
        // HOME: the video moves into PiP over the launcher; the PiP player keeps emitting events.
        window.windowList = listOf(app(youtube, pip = true), app(launcher))
        window.targetWindows = mapOf(0 to pipWindow)
        rig.tracker.onEvent(launcher, isWindowChange = true, className = "Launcher") // L2: ignored
        rig.tracker.onEvent(youtube, isWindowChange = false, className = null)
        throttle.fire() // PiP not classifying: keeps "not Shorts"
        rig.tracker.onWindowsChanged() // not visible: nothing scheduled
        assertNull(throttle.pending)
        // Closing the PiP.
        window.windowList = listOf(app(launcher))
        rig.tracker.onWindowsChanged()
        assertNull(throttle.pending)
        assertTrue(rig.log.isEmpty())
        assertFalse(rig.tracker.lastVisible)
        assertEquals(AlertState.Idle, rig.controller.snapshot.state)
        assertEquals(0, rig.deltas.sumOf { it.sessions })
    }

    @Test
    fun scenario_longVideoPipOfAnotherApp_leavingReelsForTheLauncher_isGone_LP3() {
        val rig = Rig()
        val instagram = TargetApps.INSTAGRAM
        // A long YouTube video plays in PiP over Instagram Reels (full screen): the Reels window classifies.
        window.windowList = listOf(app(youtube, pip = true), app(instagram))
        window.targetWindows = mapOf(0 to pipWindow, 1 to shortsWindow)
        rig.tracker.showTarget(pkg = instagram)
        assertTrue(rig.controller.snapshot.state is AlertState.Warning)
        assertEquals(instagram, rig.tracker.shortsPkg)
        // HOME: only the YouTube PiP (no short-form) stays over the launcher -> leaving Reels, no false siren.
        window.windowList = listOf(app(youtube, pip = true), app(launcher))
        window.targetWindows = mapOf(0 to pipWindow)
        rig.tracker.onEvent(launcher, isWindowChange = true, className = "Launcher")
        assertEquals(AlertState.Idle, rig.controller.snapshot.state) // immediate re-check: Gone
        assertNull(rig.alertTimer.pending)
        assertEquals(1, rig.deltas.sumOf { it.resisted })
        assertNull(rig.tracker.shortsPkg)
        // The YouTube PiP keeps emitting events: not Shorts (YouTube never classified), no new warning.
        rig.log.clear()
        rig.tracker.onEvent(youtube, isWindowChange = false, className = null)
        throttle.fire()
        assertTrue(rig.log.isEmpty())
        assertFalse(rig.tracker.lastVisible)
    }

    @Test
    fun shortsPkg_setByAShort_windowListOrActiveRoot_clearedByNotShortsGoneScreenOffMainActivityAndReset_LP3() {
        val t = loaded()
        shortsOnScreen()
        t.showTarget()
        assertEquals(youtube, t.shortsPkg)
        window.targetWindows = mapOf(0 to TargetWindow(shortForm = false, dialogLike = false)) // YouTube home
        t.showTarget(shortForm = false)
        assertNull(t.shortsPkg)

        // Active-root fallback (empty window list) supplies the package it classified.
        window.windowList = emptyList()
        t.showTarget()
        assertEquals(youtube, t.shortsPkg)
        window.rootPkg = launcher
        t.onEvent(launcher, isWindowChange = true, className = "Launcher") // Gone
        assertNull(t.shortsPkg)

        t.showTarget()
        assertEquals(youtube, t.shortsPkg)
        t.onScreenOff()
        assertNull(t.shortsPkg)
        t.onScreenOn()

        t.showTarget()
        t.onEvent(own, isWindowChange = true, className = main) // GONE_NOW
        assertNull(t.shortsPkg)

        t.showTarget()
        t.reset()
        assertNull(t.shortsPkg)
    }

    // ---- FIX6 L-P2: TYPE_WINDOWS_CHANGED ----

    @Test
    fun windowsChanged_beforeSettings_screenOff_orNotVisible_schedulesNothing() {
        val t = tracker() // A6: settings not loaded
        t.onWindowsChanged()
        assertNull(throttle.pending)
        assertEquals(0, window.reads)

        val l = loaded() // L2: Shorts not visible
        l.onWindowsChanged()
        assertNull(throttle.pending)
        assertEquals(0, window.reads)

        l.showTarget()
        assertTrue(l.lastVisible)
        l.onScreenOff() // A3
        l.onWindowsChanged()
        assertNull(throttle.pending)
        assertEquals(1, window.reads) // only the showTarget classification
    }

    @Test
    fun windowsChanged_whileVisible_throttledToOneClassification_goneCheckPendingUntouched() {
        val t = loaded()
        shortsOnScreen()
        t.showTarget()
        throttle.schedules = 0
        val reads = window.reads
        repeat(3) { t.onWindowsChanged() }
        assertEquals(1, throttle.schedules)
        assertEquals(VisibilityTracker.THROTTLE_MS, throttle.delay)
        assertEquals(reads, window.reads) // trailing: nothing classified yet
        assertFalse(t.goneCheckPending)
        throttle.fire()
        assertEquals(reads + 1, window.reads)
        assertEquals(listOf<AlertEvent>(ShortsVisible), events)

        // A chat head's RECHECK left a re-check open: a windows change neither sets nor clears it.
        window.windowList = listOf(chatHead, app(youtube))
        window.targetWindows = mapOf(1 to shortsWindow)
        t.onEvent(messenger, isWindowChange = true, className = "ChatHead")
        assertTrue(t.goneCheckPending)
        t.onWindowsChanged()
        assertTrue(t.goneCheckPending)
        assertEquals(2, throttle.schedules) // the RECHECK follow-up already pending: not scheduled again
    }

    @Test
    fun scenario_b3_sameAppDialogOverShorts_warningContinues_notResisted() {
        val rig = Rig()
        shortsOnScreen()
        rig.tracker.showTarget()
        val warning = rig.controller.snapshot.state
        assertTrue(warning is AlertState.Warning)
        // YouTube's modal account picker: only the dialog window is reported.
        window.targetWindows = mapOf(0 to dialogWindow)
        rig.log.clear()
        rig.tracker.onEvent(youtube, isWindowChange = true, className = "android.app.Dialog")
        throttle.fire()
        assertEquals(warning, rig.controller.snapshot.state)
        assertEquals(0, rig.deltas.sumOf { it.resisted })
        // Dialog closed: the Shorts window is back, nothing restarts (no second vibration, same deadline).
        window.targetWindows = mapOf(0 to shortsWindow)
        rig.tracker.onEvent(youtube, isWindowChange = true, className = "WatchWhileActivity")
        throttle.fire()
        assertEquals(warning, rig.controller.snapshot.state)
        assertTrue(rig.log.isEmpty())
        assertEquals(1, rig.deltas.sumOf { it.sessions })
    }

    @Test
    fun scenario_b4_reconnectWhileAShortIsPlaying_warnsWithoutAnyEvent() {
        shortsOnScreen()
        val rig = Rig() // its init fires the L-R4 classification with the Short already on screen
        assertTrue(rig.controller.snapshot.state is AlertState.Warning)
        assertEquals(listOf("vibrate"), rig.log)
    }

    // ==== FZ5: re-arm across a reconnect (FINAL_V1 A2 issue 3, Lead decision (a)) ====

    private class FakeRearmStore : RearmStore {
        var at: Long? = null
        override fun load(): Long? = at
        override fun save(atMs: Long) { at = atMs }
        override fun clear() { at = null }
    }

    /** Connection 1: Shorts, siren, emergency unlock while staying on the Short; then the process dies. */
    private fun emergencyThenProcessDeath(store: FakeRearmStore): Rig {
        shortsOnScreen()
        val rig = Rig(store = store)
        rig.emergencyUnlockOnShorts()
        assertEquals(rig.now, store.at)
        return rig // abandoned: no teardown runs on a crash or LMK kill
    }

    /** Connection 2 on the same Short, before its L-R4 classification. */
    private fun reconnect(store: FakeRearmStore, old: Rig, afterMs: Long = 60_000L, stepsOk: Boolean = true) =
        Rig(store = store, startNow = old.now + afterMs, settle = false, records = old.records, stepsOk = stepsOk)

    /** Swipe home, then open Shorts again. */
    private fun Rig.leaveAndReopenShorts() {
        window.windowList = listOf(app(launcher))
        tracker.onEvent(launcher, isWindowChange = true, className = "Launcher")
        assertFalse(controller.snapshot.shortsVisible)
        now += 60_000L
        shortsOnScreen()
        tracker.onEvent(youtube, isWindowChange = true, className = "WatchWhileActivity")
        throttle.fire()
    }

    @Test
    fun fz5_reconnectOnTheReleasedShort_strictSeedFirst_noSiren_thenLeaveAndReopen_strictSiren() {
        val store = FakeRearmStore()
        val old = emergencyThenProcessDeath(store)
        val rig = reconnect(store, old)
        rig.controller.seedStrictWindow(old.records.last()) // A11: emergency log loaded before the classification
        throttle.fire() // L-R4 sees the Short
        assertTrue(rig.log.isEmpty())
        assertFalse(rig.sirenOn)
        assertEquals(AlertState.Idle, rig.controller.snapshot.state)
        assertTrue(rig.controller.snapshot.rearmRequired)
        assertTrue(rig.controller.snapshot.shortsVisible)
        assertEquals(0, rig.deltas.sumOf { it.sirens })
        assertNotNull(store.at)

        rig.leaveAndReopenShorts()
        assertNull(store.at) // cleared when the re-arm ended (ShortsGone)
        assertEquals(listOf("vibrate", "siren.start"), rig.log) // strict window: siren at once
    }

    @Test
    fun fz5_reconnect_strictSeedAfterTheClassification_stillNoSiren() {
        val store = FakeRearmStore()
        val old = emergencyThenProcessDeath(store)
        val rig = reconnect(store, old)
        throttle.fire()
        rig.controller.seedStrictWindow(old.records.last()) // emergency log loaded later
        assertTrue(rig.log.isEmpty())
        assertTrue(rig.controller.snapshot.rearmRequired)
        rig.leaveAndReopenShorts()
        assertEquals(listOf("vibrate", "siren.start"), rig.log)
    }

    @Test
    fun fz5_e6RearmSurvivesAReconnect_noWarningAgainOnTheSameShort() {
        val store = FakeRearmStore()
        shortsOnScreen()
        val old = Rig(store = store, stepsOk = false)
        old.tracker.showTarget()
        old.alertTimer.fire() // E6: hint instead of a siren, re-armed
        assertTrue(old.controller.snapshot.rearmRequired)
        assertNotNull(store.at)
        val rig = reconnect(store, old, stepsOk = false)
        throttle.fire()
        assertTrue(rig.log.isEmpty()) // no second warning + hint
        assertTrue(rig.controller.snapshot.rearmRequired)
        rig.leaveAndReopenShorts()
        assertEquals(listOf("vibrate"), rig.log) // re-armed after leaving: normal warning
    }

    @Test
    fun fz5_staleFlag_olderThanTheStrictWindow_isDroppedAndAlerts() {
        val store = FakeRearmStore()
        val old = emergencyThenProcessDeath(store)
        val rig = reconnect(store, old, afterMs = 30 * 60_000L) // window over
        throttle.fire()
        assertNull(store.at)
        assertFalse(rig.controller.snapshot.rearmRequired)
        assertEquals(listOf("vibrate"), rig.log) // outside the strict window: normal warning
    }

    @Test
    fun fz5_firstClassificationWithoutShorts_dropsTheFlag_laterShortsAlert() {
        val store = FakeRearmStore()
        val old = emergencyThenProcessDeath(store)
        val rig = reconnect(store, old)
        rig.controller.seedStrictWindow(old.records.last())
        window.windowList = listOf(app(launcher)) // the user left Shorts while the service was down
        throttle.fire()
        assertNull(store.at)
        assertFalse(rig.controller.snapshot.rearmRequired)
        shortsOnScreen()
        rig.tracker.onEvent(youtube, isWindowChange = true, className = "WatchWhileActivity")
        throttle.fire()
        assertEquals(listOf("vibrate", "siren.start"), rig.log) // strict siren, never a stuck re-arm
    }

    @Test
    fun fz5_realScreenOffClearsTheFlag_andItOnlyAppliesToTheFirstClassification() {
        val store = FakeRearmStore()
        val old = emergencyThenProcessDeath(store)
        old.tracker.onScreenOff() // a real screen off ends the re-arm (L-A1)
        assertNull(store.at)

        store.at = old.now // flag present again; the first classification of the next connection sees no Shorts
        window.windowList = listOf(app(launcher))
        val rig = Rig(store = store, startNow = old.now + 1_000L, records = old.records)
        assertNull(store.at)
        rig.controller.seedStrictWindow(old.records.last())
        shortsOnScreen()
        rig.tracker.onEvent(youtube, isWindowChange = true, className = "WatchWhileActivity")
        throttle.fire()
        assertFalse(rig.controller.snapshot.rearmRequired)
        assertTrue(rig.sirenOn) // strict siren: the flag did not wait for a later classification
    }

    @Test
    fun fz5_seedRearm_onlyFromIdleNotVisible_withinOneStrictWindow() {
        val rig = Rig()
        assertFalse(rig.controller.seedRearm(rig.now + 1)) // clock moved back
        assertFalse(rig.controller.seedRearm(rig.now - 30 * 60_000L)) // window over
        assertFalse(rig.controller.snapshot.rearmRequired)
        shortsOnScreen()
        rig.tracker.showTarget() // Warning, visible
        assertFalse(rig.controller.seedRearm(rig.now))
        assertFalse(rig.controller.snapshot.rearmRequired)
        window.windowList = emptyList() // nothing on screen for the next connection's first classification
        window.rootPkg = null
        val idle = Rig()
        assertTrue(idle.controller.seedRearm(idle.now - 60_000L))
        assertTrue(idle.controller.snapshot.rearmRequired)
    }

    // ==== FW1: a real screen off before the first post-connect classification ends a persisted re-arm ====

    @Test
    fun fw1_connectWithTheScreenOff_dropsThePersistedRearm_thenShortsWithinTheWindow_strictSiren() {
        val store = FakeRearmStore()
        val old = emergencyThenProcessDeath(store) // dies with the screen on, Short in front
        val rig = Rig(store = store, startNow = old.now + 60_000L, records = old.records, screenOn = false)
        assertNull(store.at) // the screen went off before the rebind
        rig.controller.seedStrictWindow(old.records.last())
        rig.tracker.onScreenOn()
        rig.tracker.onEvent(youtube, isWindowChange = false, className = null) // YouTube Shorts still in front
        throttle.fire()
        assertFalse(rig.controller.snapshot.rearmRequired)
        assertEquals(listOf("vibrate", "siren.start"), rig.log)
    }

    @Test
    fun fw1_screenOffBeforeTheFirstClassification_dropsThePersistedRearm_thenStrictSiren() {
        val store = FakeRearmStore()
        val old = emergencyThenProcessDeath(store)
        val rig = reconnect(store, old) // settings loaded, the L-R4 classification is still waiting for the throttle
        rig.controller.seedStrictWindow(old.records.last())
        rig.tracker.onScreenOff()
        assertNull(store.at)
        assertNull(throttle.pending) // the pending first classification was cancelled with the screen off
        rig.now += 60_000L
        rig.tracker.onScreenOn()
        rig.tracker.onEvent(youtube, isWindowChange = false, className = null)
        throttle.fire()
        assertFalse(rig.controller.snapshot.rearmRequired)
        assertEquals(listOf("vibrate", "siren.start"), rig.log)
    }

    @Test
    fun fw1_screenOffAfterTheFirstClassification_isHandledByTheControllerTransition() {
        val store = FakeRearmStore()
        val old = emergencyThenProcessDeath(store)
        val rig = reconnect(store, old)
        throttle.fire() // first classification: re-arm applied on the released Short
        assertTrue(rig.controller.snapshot.rearmRequired)
        rig.tracker.onScreenOff() // ScreenOff clears rearmRequired (L-A1) -> onTransition clears the value
        assertNull(store.at)
        assertFalse(rig.controller.snapshot.rearmRequired)
    }
}
