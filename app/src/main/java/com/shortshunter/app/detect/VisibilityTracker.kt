package com.shortshunter.app.detect

import com.shortshunter.app.alert.AlertEvent
import com.shortshunter.app.alert.TimerPort

/** Reads the active window once for [VisibilityTracker] (service: `rootInActiveWindow`, classifier, debug dump). */
fun interface ActiveWindowPort {
    /**
     * Reads the active window's root once and returns what [decide] returns. [decide] gets the root's package (null if
     * there is no root or it has no package) and `isShortForm(pkg)`, which runs the classifier on that root (only
     * valid while [decide] runs). The root is released before this returns.
     */
    fun read(decide: (rootPkg: String?, isShortForm: (pkg: String) -> Boolean) -> Boolean?): Boolean?
}

/**
 * The service's visibility bookkeeping (architecture §6, M16 §3, FIX1 A3/A6/A13; pure tier, main thread only):
 * turns accessibility events into ShortsVisible / ShortsGone for the controller ([dispatch]) and owns everything
 * the service used to keep in fields — the last emitted result (§6.3 dedup), the GoneFilter re-check flag, the
 * 300 ms classification throttle ([throttle]), the watch-time checkpoint ([checkpointTimer], L3) and the screen state.
 *
 * - Settings not loaded yet ([onSettings] never called): every event is ignored (A6), so DataStore defaults never
 *   classify a toggled-off app or skip free time.
 * - Screen off ([onScreenOff] until [onScreenOn], or `screenOn = false` at connect): every event is ignored and no
 *   ShortsVisible is emitted (A3, E1), so nothing can start an alert with the screen off.
 * - After a screen off nothing is visible, so no ShortsGone follows; the state machine clears its re-arm on ScreenOff
 *   (L-A1), which keeps the next Shorts session alerting.
 *
 * @param ownPackage our package (overlay windows never mean "left Shorts", our MainActivity does)
 * @param mainActivityClass fully qualified class of our MainActivity
 * @param window reads and classifies the active window
 * @param imePackage current default keyboard package (read fresh on each use), null if unknown
 * @param dispatch the controller's dispatch
 * @param onCheckpoint records the open watch period (every [CHECKPOINT_MS] while Shorts is visible)
 * @param screenOn screen state when the service connects (`PowerManager.isInteractive`)
 */
class VisibilityTracker(
    private val ownPackage: String,
    private val mainActivityClass: String,
    private val window: ActiveWindowPort,
    private val imePackage: () -> String?,
    private val throttle: TimerPort,
    private val checkpointTimer: TimerPort,
    private val dispatch: (AlertEvent) -> Unit,
    private val onCheckpoint: () -> Unit,
    screenOn: Boolean,
) {
    /** Enabled target packages from the latest settings; null until the first settings emission (A6). */
    private var targets: Set<String>? = null
    private var screenOn = screenOn
    private var classifyPending = false

    /** Last classifier result emitted to the controller (§6.3: only changes are forwarded). */
    var lastVisible = false
        private set

    /** A foreign window change asked the next classification to re-check whether Shorts is still in front. */
    var goneCheckPending = false
        private set

    /** Settings (re)loaded: [enabledTargets] = `AppSettings.enabledPackages()`. The first call enables detection. */
    fun onSettings(enabledTargets: Set<String>) {
        targets = enabledTargets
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

    /** E1: screen went off: drop pending work, forget visibility and stop the alert ([AlertEvent.ScreenOff]). */
    fun onScreenOff() {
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

    /** §6.2: trailing throttle for target events (and the RECHECK follow-up), at most one per [THROTTLE_MS]. */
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
        // §6.4 via GoneFilter: system UI / keyboard / own package never emit ShortsGone here. The root carries no
        // activity class, so opening our MainActivity is handled by the event path (GONE_NOW).
        val visible = window.read { rootPkg, isShortForm ->
            val decision = GoneFilter.onActiveRoot(rootPkg, enabled, ownPackage, imePackage(), goneCheckPending)
            goneCheckPending = GoneFilter.pendingAfter(decision, goneCheckPending, immediate)
            when (decision) {
                RootDecision.Keep -> null
                RootDecision.Gone -> false
                is RootDecision.Classify -> isShortForm(decision.pkg)
            }
        }
        if (visible != null) emit(visible)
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
