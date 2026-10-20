package com.shortshunter.app.detect

import android.accessibilityservice.AccessibilityService
import android.content.ComponentName
import android.content.Intent
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.util.Log
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import com.shortshunter.app.BuildConfig
import com.shortshunter.app.alert.AlertController
import com.shortshunter.app.alert.AlertEvent
import com.shortshunter.app.alert.AlertState
import com.shortshunter.app.alert.EnvPort
import com.shortshunter.app.alert.HandlerTimer
import com.shortshunter.app.effects.OverlayPresenter
import com.shortshunter.app.effects.SirenPlayer
import com.shortshunter.app.effects.VibrationController
import com.shortshunter.app.env.CallStateMonitor
import com.shortshunter.app.env.ScreenStateMonitor
import com.shortshunter.app.env.SleepWindow
import com.shortshunter.app.env.StepSensor
import com.shortshunter.app.settings.AppSettings
import com.shortshunter.app.settings.EmergencyLogRepository
import com.shortshunter.app.settings.SettingsRepository
import com.shortshunter.app.stats.StatsRepository
import com.shortshunter.app.stats.StatsTracker
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import java.time.ZoneId

/**
 * The accessibility service (M07, v2 M16): turns accessibility events into ShortsVisible/ShortsGone for
 * [AlertController] and wires all ports, monitors, stats recording (M13), daily free time (D8) and the live
 * [ServiceStatus]. Pipeline per `01_SYSTEM_ARCHITECTURE.md` §6, with "left Shorts" decided by [GoneFilter] (M16 §3).
 * Everything runs on the main looper (architecture §2).
 *
 * P2: screen structure is read only to classify; nothing is stored unless debug dump mode is on (D7). Stats hold
 * counts and durations only.
 * P3: this service never calls performAction, dispatchGesture or performGlobalAction.
 */
class ShortsHunterService : AccessibilityService() {

    private val main = Handler(Looper.getMainLooper())
    /** Settings collection; created per connection, cancelled in [tearDown]. */
    private var scope: CoroutineScope? = null

    /** Latest settings from DataStore; defaults until the first emission. */
    @Volatile private var settings = AppSettings()

    private var controller: AlertController? = null
    private var vibration: VibrationController? = null
    private var siren: SirenPlayer? = null
    private var overlay: OverlayPresenter? = null
    private var steps: StepSensor? = null
    private var timer: HandlerTimer? = null
    private var screenMonitor: ScreenStateMonitor? = null
    private var callMonitor: CallStateMonitor? = null
    private var dumper: ScreenDumper? = null
    private var stats: StatsRepository? = null
    private var tracker: StatsTracker? = null
    private var tornDown = false

    /** Last classifier result emitted to the controller. */
    private var lastVisible = false
    private var classifyPending = false

    /** A foreign window change asked the next classification to re-check whether Shorts is still in front. */
    private var goneCheckPending = false

    /** Last TYPE_WINDOW_STATE_CHANGED class name per target package (debug dump header only). */
    private val lastWindowClass = HashMap<String, String>()

    private val classifyRunnable = Runnable {
        classifyPending = false
        classifyActiveWindow(immediate = false)
    }

    /**
     * Lead decision L3: while Shorts is visible, records the open watch period every [CHECKPOINT_MS] so a process
     * death loses at most that much watch time (and free time). Started/stopped in [emit]; stopped on screen off and
     * teardown.
     */
    private val checkpointRunnable = object : Runnable {
        override fun run() {
            val t = tracker ?: return
            stats?.add(t.checkpoint(System.currentTimeMillis()))
            main.postDelayed(this, CHECKPOINT_MS)
        }
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        if (controller != null) tearDown() // Reconnect without unbind: release the previous wiring first.
        tornDown = false
        val settingsRepo = SettingsRepository.get(this)
        // Obtained early so their async loads finish long before any siren (M04 review note) or free-time check.
        val emergencyLog = EmergencyLogRepository.get(this)
        val statsRepo = StatsRepository.get(this).also { stats = it }
        val statsTracker = StatsTracker().also { tracker = it }

        val vib = VibrationController(this).also { vibration = it }
        val sir = SirenPlayer(this).also { siren = it }
        val ovl = OverlayPresenter(this).also { overlay = it }
        val stp = StepSensor(this).also { steps = it }
        val tmr = HandlerTimer(main).also { timer = it }

        val calls = CallStateMonitor(this) { inCall ->
            if (inCall) controller?.dispatch(AlertEvent.CallStarted) else controller?.onCallEnded()
        }
        callMonitor = calls

        val env = object : EnvPort {
            override fun nowMs(): Long = System.currentTimeMillis()
            override fun inSleepWindow(nowMs: Long): Boolean {
                val s = settings
                return s.sleepEnabled && SleepWindow.contains(
                    s.sleepStartMinute,
                    s.sleepEndMinute,
                    SleepWindow.minuteOfDay(nowMs, ZoneId.systemDefault()),
                )
            }
            override fun inCall(): Boolean = calls.isInCall()

            /** D8: fail-closed (no free time) until today's stored watch time is known (M13 Q3). Memory reads only. */
            override fun allowanceLeftMs(nowMs: Long): Long {
                if (!statsRepo.loaded.value) return 0L
                val watchedMs = statsRepo.today(nowMs).watchMs + statsTracker.openSessionMs(nowMs)
                return maxOf(0L, settings.dailyAllowanceMin * 60_000L - watchedMs)
            }
        }

        controller = AlertController(
            vib, sir, ovl, stp, tmr, emergencyLog, env,
            config = { settings.toAlertConfig() },
            onError = { Log.w(TAG, "alert effect or observer failed", it) },
            onTransition = { prev, event, next, now ->
                ServiceStatus.publish(next.state)
                statsRepo.add(statsTracker.onTransition(prev, event, next, now)) // memory now, writes coalesced
            },
        )

        val sc = CoroutineScope(SupervisorJob() + Dispatchers.Main).also { scope = it }
        settingsRepo.settings
            .onEach { settings = it }
            .launchIn(sc)

        screenMonitor = ScreenStateMonitor(
            context = this,
            onScreenOff = {
                main.removeCallbacks(classifyRunnable)
                main.removeCallbacks(checkpointRunnable) // ScreenOff closes the watch period
                classifyPending = false
                goneCheckPending = false
                lastVisible = false
                controller?.dispatch(AlertEvent.ScreenOff)
            },
            onScreenOn = {},
        ).also { it.start() }
        // start() does not report the initial state; EnvPort.inCall() samples it per event instead.
        calls.start()
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent) {
        if (controller == null) return
        val pkg = event.packageName?.toString() ?: return
        val isWindowChange = event.eventType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED

        // §6.1 / §6.4 via GoneFilter (M16 §3): non-target (or toggled-off) package; only its window changes matter.
        if (pkg !in settings.enabledPackages()) {
            if (!isWindowChange) return
            val decision = GoneFilter.forVisibility( // L2: no RECHECK while Shorts is not visible
                GoneFilter.onForeignWindowChange(
                    pkg, event.className?.toString(), packageName, MAIN_ACTIVITY, currentImePackage(),
                ),
                lastVisible,
            )
            goneCheckPending = GoneFilter.pendingAfter(decision, goneCheckPending)
            when (decision) {
                ForeignWindowDecision.IGNORE -> Unit
                ForeignWindowDecision.GONE_NOW -> { // opening ShortsHunter = leaving Shorts
                    main.removeCallbacks(classifyRunnable)
                    classifyPending = false
                    emit(false)
                }
                // Maybe only a floating window over Shorts: check the active window now (leaving right before the
                // warning deadline must not turn into a siren) and again after the throttle (root not switched yet).
                ForeignWindowDecision.RECHECK -> {
                    classifyActiveWindow(immediate = true)
                    scheduleClassify()
                }
            }
            return
        }

        if (isWindowChange) lastWindowClass[pkg] = event.className?.toString().orEmpty()
        scheduleClassify()
    }

    /** §6.2: trailing throttle for target events (and the RECHECK follow-up), at most one per [THROTTLE_MS]. */
    private fun scheduleClassify() {
        if (classifyPending) return
        classifyPending = true
        main.postDelayed(classifyRunnable, THROTTLE_MS)
    }

    /** [immediate]: the unthrottled RECHECK classification (L1: it clears `goneCheckPending` only on Gone). */
    private fun classifyActiveWindow(immediate: Boolean) {
        if (controller == null) return
        val root = rootInActiveWindow
        try {
            val s = settings
            // §6.4 via GoneFilter: system UI / keyboard / own package never emit ShortsGone here. The root carries no
            // activity class, so opening our MainActivity is handled by the event path (GONE_NOW).
            val decision = GoneFilter.onActiveRoot(
                root?.packageName?.toString(), s.enabledPackages(), packageName, currentImePackage(), goneCheckPending,
            )
            goneCheckPending = GoneFilter.pendingAfter(decision, goneCheckPending, immediate)
            when (decision) {
                RootDecision.Keep -> Unit
                RootDecision.Gone -> emit(false)
                is RootDecision.Classify -> if (root != null) {
                    val pkg = decision.pkg
                    // D7: debug builds only; P2: opt-in only. Whole-app targets (D9) have nothing to learn: no dump.
                    if (BuildConfig.DEBUG && s.debugDump && ShortFormRules.DEFAULT[pkg]?.wholeApp != true) {
                        val d = dumper ?: ScreenDumper(this).also { dumper = it }
                        d.dump(root, pkg, lastWindowClass[pkg])
                    }
                    emit(ShortFormClassifier.isShortForm(pkg, AccessibilityUiNode(root)))
                }
            }
        } finally {
            root?.recycleCompat()
        }
    }

    /**
     * Package of the current default keyboard, read fresh on each call so a keyboard switch is picked up
     * (only called for non-target window-state events and classifications). Null if unset or unparsable.
     */
    private fun currentImePackage(): String? {
        val id = try {
            Settings.Secure.getString(contentResolver, Settings.Secure.DEFAULT_INPUT_METHOD)
        } catch (e: SecurityException) {
            null
        } ?: return null
        return ComponentName.unflattenFromString(id)?.packageName
    }

    /** §6.3: forward only changes of the classifier boolean; the watch checkpoint (L3) runs while it is true. */
    private fun emit(visible: Boolean) {
        if (visible == lastVisible) return
        lastVisible = visible
        main.removeCallbacks(checkpointRunnable)
        if (visible) main.postDelayed(checkpointRunnable, CHECKPOINT_MS)
        controller?.dispatch(if (visible) AlertEvent.ShortsVisible else AlertEvent.ShortsGone)
    }

    override fun onInterrupt() = Unit

    override fun onUnbind(intent: Intent?): Boolean {
        tearDown()
        return super.onUnbind(intent)
    }

    override fun onDestroy() {
        tearDown()
        super.onDestroy()
    }

    /**
     * Stops the alert, persists stats once and releases everything. Idempotent (onUnbind and onDestroy both call it).
     */
    private fun tearDown() {
        if (tornDown) return
        tornDown = true
        main.removeCallbacks(classifyRunnable)
        main.removeCallbacks(checkpointRunnable) // the teardown flush below records the open period
        classifyPending = false
        goneCheckPending = false
        try {
            controller?.shutdown()
        } finally {
            // Defensive: restore alarm volume, remove overlay window, release sensor (M05 review note).
            siren?.stop()
            overlay?.hide()
            vibration?.cancel()
            steps?.stop()
            timer?.cancel()
            screenMonitor?.stop()
            callMonitor?.stop()
            dumper?.shutdown()
            scope?.cancel()
            ServiceStatus.publish(AlertState.Idle)
            val statsRepo = stats
            val statsTracker = tracker
            scope = null
            controller = null
            screenMonitor = null
            callMonitor = null
            dumper = null
            stats = null
            tracker = null
            lastVisible = false
            // Stats last: close a visible period that is still open (the ScreenOff from shutdown() normally closed
            // it already), then persist the pending deltas now instead of after the coalescing delay.
            if (statsRepo != null && statsTracker != null) {
                statsRepo.add(statsTracker.flush(System.currentTimeMillis()))
                statsRepo.flush()
            }
        }
    }

    @Suppress("DEPRECATION")
    private fun AccessibilityNodeInfo.recycleCompat() {
        if (Build.VERSION.SDK_INT < 33) recycle()
    }

    private companion object {
        const val TAG = "ShortsHunterService"
        const val MAIN_ACTIVITY = "com.shortshunter.app.MainActivity"
        const val THROTTLE_MS = 300L
        /** L3: watch-time checkpoint interval while Shorts is visible. */
        const val CHECKPOINT_MS = 60_000L
    }
}
