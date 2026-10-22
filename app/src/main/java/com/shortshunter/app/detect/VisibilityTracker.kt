package com.shortshunter.app.detect

import com.shortshunter.app.alert.AlertEvent
import com.shortshunter.app.alert.TimerPort

/** Reads what is on screen for [VisibilityTracker] (service: `getWindows()`, `rootInActiveWindow`, classifier). */
interface ScreenPort {
    /**
     * Reads the on-screen windows once (top first; empty when the system reports none) and returns what [decide]
     * returns. `inspect(index)` reads that window's root: classifier result (and the debug dump) plus whether the
     * window is dialog-like; it is only valid while [decide] runs. Every window and root is released before this
     * returns.
     */
    fun readWindows(
        decide: (windows: List<WindowSnapshot>, inspect: (index: Int) -> TargetWindow) -> ScreenDecision?,
    ): ScreenDecision?

    /**
     * Fallback: reads the active window's root once and returns what [decide] returns. [decide] gets the root's
     * package (null if there is no root or it has no package) and `isShortForm(pkg)`, which runs the classifier on
     * that root (only valid while [decide] runs). The root is released before this returns.
     */
    fun readActiveRoot(
        decide: (rootPkg: String?, isShortForm: (pkg: String) -> Boolean) -> ScreenDecision,
    ): ScreenDecision
}

/**
 * The service's visibility bookkeeping (architecture §6, M16 §3, FIX1 A3/A6/A13, FIX2; pure tier, main thread only):
 * turns accessibility events into ShortsVisible / ShortsGone for the controller ([dispatch]) and owns everything
 * the service used to keep in fields — the last emitted result (§6.3 dedup), the GoneFilter re-check flag, the
 * 300 ms classification throttle ([throttle]), the watch-time checkpoint ([checkpointTimer], L3) and the screen state.
 *
 * - Settings not loaded yet ([onSettings] never called): every event is ignored (A6), so DataStore defaults never
 *   classify a toggled-off app or skip free time. The first settings emission runs one classification (FIX2 L-R4),
 *   so a Short already on screen when the service (re)connects is detected without waiting for an event.
 * - Classification looks at every visible application window ([GoneFilter.onWindows], FIX2 L-R3 / FIX4 L-P1: a Short
 *   in picture-in-picture is still watching, a same-app dialog over Shorts is not leaving) and falls back to the
 *   active window's root ([GoneFilter.onActiveRoot]) when the system reports no windows.
 * - Only a PiP window of the package that last classified as Shorts ([shortsPkg]) keeps the last result (FIX4 L-P3).
 * - A window-list change ([onWindowsChanged], FIX4 L-P2) re-classifies while Shorts is visible, so closing a PiP
 *   Short (no other app's window-state change follows) ends the session.
 * - Screen off ([onScreenOff] until [onScreenOn], or `screenOn = false` at connect): every event is ignored and no
 *   ShortsVisible is emitted (A3, E1), so nothing can start an alert with the screen off.
 * - After a screen off nothing is visible, so no ShortsGone follows; the state machine clears its re-arm on ScreenOff
 *   (L-A1), which keeps the next Shorts session alerting.
 *
 * @param ownPackage our package (overlay windows never mean "left Shorts", our MainActivity does)
 * @param mainActivityClass fully qualified class of our MainActivity
 * @param screen reads and classifies the on-screen windows
 * @param imePackage current default keyboard package (read fresh on each use), null if unknown
 * @param dispatch the controller's dispatch
 * @param onCheckpoint records the open watch period (every [CHECKPOINT_MS] while Shorts is visible)
 * @param screenOn screen state when the service connects (`PowerManager.isInteractive`)
 * @param onFirstClassification called once, with the result of the first classification that runs after connect,
 *   before anything is dispatched (FZ5: `RearmPersistence.onFirstClassification`). A real screen off seen before that
 *   classification, or a connect with the screen off, resolves it with `false` instead (FW1: a screen off ends a
 *   re-arm, L-A1, so a persisted one must not survive it).
 */
class VisibilityTracker(
    private val ownPackage: String,
    private val mainActivityClass: String,
    private val screen: ScreenPort,
    private val imePackage: () -> String?,
    private val throttle: TimerPort,
    private val checkpointTimer: TimerPort,
    private val dispatch: (AlertEvent) -> Unit,
    private val onCheckpoint: () -> Unit,
    screenOn: Boolean,
    private val onFirstClassification: (shortsVisible: Boolean) -> Unit = {},
) {
    /** FZ5: [onFirstClassification] not called yet for this connection. */
    private var firstClassification = true

    /** Enabled target packages from the latest settings; null until the first settings emission (A6). */
    private var targets: Set<String>? = null
    private var screenOn = screenOn

    init {
        if (!screenOn) resolveFirstClassification(false) // FW1: connected with the screen off
    }

    private var classifyPending = false

    /** Last classifier result emitted to the controller (§6.3: only changes are forwarded). */
    var lastVisible = false
        private set

    /**
     * FIX4 L-P3: package of the window that last classified as Shorts; null while Shorts is not visible. Set by a
     * `Classified(true)`, kept by Keep, cleared by Gone / `Classified(false)` / GONE_NOW / screen off / reset.
     */
    var shortsPkg: String? = null
        private set

    /** A foreign window change asked the next classification to re-check whether Shorts is still in front. */
    var goneCheckPending = false
        private set

    /**
     * Settings (re)loaded: [enabledTargets] = `AppSettings.enabledPackages()`. The first call enables detection and
     * schedules one classification (FIX2 L-R4: a Short already in front at connect is detected).
     */
    fun onSettings(enabledTargets: Set<String>) {
        val first = targets == null
        targets = enabledTargets
        if (first && screenOn) scheduleClassify()
    }

    /**
     * Accessibility event from [pkg] ([isWindowChange] = `TYPE_WINDOW_STATE_CHANGED`, [className] = its class).
     * Returns true when it was taken as an enabled target's event (a classification is scheduled), false when it was
     * ignored or handled as a foreign window change.
     */
    fun onEvent(pkg: String, isWindowChange: Boolean, className: String?): Boolean {
        val enabled = targets ?: return false // A6: settings not loaded yet
        if (!screenOn) return false // A3: nothing is detected while the screen is off
        if (pkg in enabled) {
            scheduleClassify()
            return true
        }
        // §6.1 / §6.4 via GoneFilter: a non-target (or toggled-off) package; only its window changes matter.
        if (isWindowChange) onForeignWindowChange(pkg, className)
        return false
    }

    /**
     * FIX4 L-P2: `TYPE_WINDOWS_CHANGED` (no package; e.g. a PiP window closed over the launcher, which fires no other
     * app's window-state change). While Shorts is visible it schedules the throttled classification; before settings
     * (A6), with the screen off (A3) or while Shorts is not visible (L2: nothing to end) it does nothing. It never
     * touches [goneCheckPending].
     */
    fun onWindowsChanged() {
        if (targets == null || !screenOn || !lastVisible) return
        scheduleClassify()
    }

    /** E1: screen went off: drop pending work, forget visibility and stop the alert ([AlertEvent.ScreenOff]). */
    fun onScreenOff() {
        resolveFirstClassification(false) // FW1: a real screen off before the first classification ends the re-arm
        screenOn = false
        clear()
        dispatch(AlertEvent.ScreenOff)
    }

    /** Screen went on: detection resumes with the next event. */
    fun onScreenOn() {
        screenOn = true
    }

    /** Service teardown: cancels the throttle and the checkpoint and forgets visibility; dispatches nothing. */
    fun reset() {
        clear()
    }

    private fun clear() {
        cancelClassify()
        checkpointTimer.cancel() // ScreenOff / teardown close the watch period themselves
        goneCheckPending = false
        lastVisible = false
        shortsPkg = null
    }

    private fun onForeignWindowChange(pkg: String, className: String?) {
        val decision = GoneFilter.forVisibility( // L2: no RECHECK while Shorts is not visible
            GoneFilter.onForeignWindowChange(pkg, className, ownPackage, mainActivityClass, imePackage()),
            lastVisible,
        )
        goneCheckPending = GoneFilter.pendingAfter(decision, goneCheckPending)
        when (decision) {
            ForeignWindowDecision.IGNORE -> Unit
            ForeignWindowDecision.GONE_NOW -> { // opening ShortsHunter = leaving Shorts
                cancelClassify()
                shortsPkg = null
                emit(false)
            }
            // Maybe only a floating window over Shorts: check the active window now (leaving right before the warning
            // deadline must not turn into a siren) and again after the throttle (root not switched yet).
            ForeignWindowDecision.RECHECK -> {
                classify(immediate = true)
                scheduleClassify()
            }
        }
    }

    /**
     * §6.2: trailing throttle for target events (and the RECHECK follow-up, windows changes: L-P2), at most one per
     * [THROTTLE_MS].
     */
    private fun scheduleClassify() {
        if (classifyPending) return
        classifyPending = true
        throttle.schedule(THROTTLE_MS) {
            classifyPending = false
            classify(immediate = false)
        }
    }

    private fun cancelClassify() {
        throttle.cancel()
        classifyPending = false
    }

    /** [immediate]: the unthrottled RECHECK classification (L1: it clears [goneCheckPending] only on Gone). */
    private fun classify(immediate: Boolean) {
        val enabled = targets ?: return
        if (!screenOn) return
        val ime = imePackage()
        // §6.4 via GoneFilter: system UI / keyboard / own package never emit ShortsGone here. Opening our MainActivity
        // is handled by the event path (GONE_NOW). FIX2 L-R3: the window list first, the active root if it is empty.
        val decision = screen.readWindows { windows, inspect ->
            if (windows.isEmpty()) null
            else GoneFilter.onWindows(windows, enabled, ownPackage, ime, goneCheckPending, shortsPkg, inspect)
        } ?: screen.readActiveRoot { rootPkg, isShortForm ->
            GoneFilter.fromActiveRoot(
                GoneFilter.onActiveRoot(rootPkg, enabled, ownPackage, ime, goneCheckPending),
                isShortForm,
            )
        }
        goneCheckPending = GoneFilter.pendingAfter(decision, goneCheckPending, immediate)
        shortsPkg = when (decision) { // L-P3
            ScreenDecision.Keep -> shortsPkg
            ScreenDecision.Gone -> null
            is ScreenDecision.Classified -> decision.shortsPkg
        }
        resolveFirstClassification((decision as? ScreenDecision.Classified)?.shortsVisible == true && !lastVisible)
        when (decision) {
            ScreenDecision.Keep -> Unit
            ScreenDecision.Gone -> emit(false)
            is ScreenDecision.Classified -> emit(decision.shortsVisible)
        }
    }

    /** FZ5/FW1: [onFirstClassification] once per connection (first classification, screen off, or off at connect). */
    private fun resolveFirstClassification(shortsVisible: Boolean) {
        if (!firstClassification) return
        firstClassification = false
        onFirstClassification(shortsVisible)
    }

    /** §6.3: forward only changes of the classifier boolean; the watch checkpoint (L3) runs while it is true. */
    private fun emit(visible: Boolean) {
        if (visible == lastVisible) return
        if (visible && !screenOn) return // A3
        lastVisible = visible
        checkpointTimer.cancel()
        if (visible) scheduleCheckpoint()
        dispatch(if (visible) AlertEvent.ShortsVisible else AlertEvent.ShortsGone)
    }

    private fun scheduleCheckpoint() {
        checkpointTimer.schedule(CHECKPOINT_MS) {
            onCheckpoint()
            scheduleCheckpoint()
        }
    }

    companion object {
        /** §6.2: classification throttle (trailing). */
        const val THROTTLE_MS = 300L

        /** L3: watch-time checkpoint interval while Shorts is visible. */
        const val CHECKPOINT_MS = 60_000L
    }
}
