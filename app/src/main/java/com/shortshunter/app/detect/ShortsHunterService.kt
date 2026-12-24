package com.shortshunter.app.detect

import android.accessibilityservice.AccessibilityService
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Rect
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.provider.Settings
import android.util.Log
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import android.view.accessibility.AccessibilityWindowInfo
import androidx.core.content.edit
import com.shortshunter.app.BuildConfig
import com.shortshunter.app.alert.AlertController
import com.shortshunter.app.alert.AlertEvent
import com.shortshunter.app.alert.AlertState
import com.shortshunter.app.alert.EnvPort
import com.shortshunter.app.alert.HandlerTimer
import com.shortshunter.app.effects.AlarmVolumeGuard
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
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.launch
import java.time.ZoneId

/**
 * The accessibility service (M07, v2 M16): turns accessibility events into ShortsVisible/ShortsGone for
 * [AlertController] and wires all ports, monitors, stats recording (M13), daily free time (D8) and the live
 * [ServiceStatus]. Pipeline per `01_SYSTEM_ARCHITECTURE.md` §6, with "left Shorts" decided by [GoneFilter] (M16 §3);
 * the visibility bookkeeping (dedup, re-check flag, throttle, watch checkpoint, screen state, settings gate) lives in
 * the pure, unit-tested [VisibilityTracker] (FIX1 A13); this class only adapts Android to it. FIX2 L-R3: Shorts is
 * decided over the visible application windows (`flagRetrieveInteractiveWindows`), see [readWindows]; FIX6 L-P2:
 * `TYPE_WINDOWS_CHANGED` re-classifies while Shorts is visible (a closed PiP Short).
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

    /** Latest settings from DataStore; defaults until the first emission (events are ignored until then, A6). */
    @Volatile private var settings = AppSettings()

    private var controller: AlertController? = null
    private var vibration: VibrationController? = null
    private var siren: SirenPlayer? = null
    private var overlay: OverlayPresenter? = null
    private var steps: StepSensor? = null
    private var timer: HandlerTimer? = null
    private var classifyTimer: HandlerTimer? = null
    private var checkpointTimer: HandlerTimer? = null
    private var visibility: VisibilityTracker? = null
    private var screenMonitor: ScreenStateMonitor? = null
    private var callMonitor: CallStateMonitor? = null
    private var dumper: ScreenDumper? = null
    private var stats: StatsRepository? = null
    private var tracker: StatsTracker? = null
    private var tornDown = false

    /** FZ5: re-arm kept across reconnects; null from the start of [tearDown] (its ScreenOff must not clear it). */
    private var rearm: RearmPersistence? = null

    /** Last TYPE_WINDOW_STATE_CHANGED class name per target package (debug dump header only). */
    private val lastWindowClass = HashMap<String, String>()

    override fun onServiceConnected() {
        super.onServiceConnected()
        // FIX1 L-A2 (D6/P4): a siren or preview of a process that died (force stop, crash) left STREAM_ALARM raised.
        AlarmVolumeGuard.restorePending(this)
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
            if (inCall) {
                controller?.dispatch(AlertEvent.CallStarted)
                sir.stop() // P4/D15: also cuts an unlock fanfare (state already Idle -> no StopSiren); idempotent
            } else {
                controller?.onCallEnded()
            }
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

        val rearmPersistence = RearmPersistence(PrefsRearmStore(this)) { at -> controller?.seedRearm(at) ?: false }
            .also { rearm = it }
        val ctl = AlertController(
            vib, sir, ovl, stp, tmr, emergencyLog, env,
            config = { settings.toAlertConfig() },
            onError = { Log.w(TAG, "alert effect or observer failed", it) },
            onTransition = { prev, event, next, now ->
                ServiceStatus.publish(next.state)
                if (next.shortsVisible && !prev.shortsVisible) ShortFormHook.onEntered?.invoke(this)
                rearm?.onTransition(prev, next, now) // FZ5: persist / clear the re-arm (synchronous)
                statsRepo.add(statsTracker.onTransition(prev, event, next, now)) // memory now, writes coalesced
            },
        ).also { controller = it }

        val vis = VisibilityTracker(
            ownPackage = packageName,
            mainActivityClass = MAIN_ACTIVITY,
            screen = object : ScreenPort {
                override fun readWindows(
                    decide: (List<WindowSnapshot>, (Int) -> TargetWindow) -> ScreenDecision?,
                ): ScreenDecision? = this@ShortsHunterService.readWindows(decide)

                override fun readActiveRoot(
                    decide: (String?, (String) -> Boolean) -> ScreenDecision,
                ): ScreenDecision = this@ShortsHunterService.readActiveRoot(decide)
            },
            imePackage = ::currentImePackage,
            throttle = HandlerTimer(main).also { classifyTimer = it },
            checkpointTimer = HandlerTimer(main).also { checkpointTimer = it },
            dispatch = ctl::dispatch,
            // L3: a process death loses at most one checkpoint interval of watch time (and free time).
            onCheckpoint = { statsRepo.add(statsTracker.checkpoint(System.currentTimeMillis())) },
            // A3: start in the real screen state; the monitor below keeps it current.
            screenOn = (getSystemService(POWER_SERVICE) as? PowerManager)?.isInteractive ?: true,
            // FZ5: a re-arm from before the reconnect applies only to the first classification after connect.
            onFirstClassification = rearmPersistence::onFirstClassification,
        ).also { visibility = it }

        val sc = CoroutineScope(SupervisorJob() + Dispatchers.Main).also { scope = it }
        settingsRepo.settings
            .onEach {
                settings = it
                vis.onSettings(it.enabledPackages()) // A6: the first emission enables detection
            }
            .launchIn(sc)
        // A11 + A16: once the emergency log is loaded, restore strict mode from its latest unlock and re-render a
        // running siren's card with the real "unlocks left" (the fail-closed log showed none until then).
        sc.launch {
            emergencyLog.loaded.first { it }
            ctl.seedStrictWindow(emergencyLog.entries.value.maxOrNull())
            ctl.refreshOverlay()
        }

        screenMonitor = ScreenStateMonitor(
            context = this,
            onScreenOff = {
                vis.onScreenOff() // E1: resets visibility, closes the watch period, stops the alert
                sir.stop() // P4/D15: also cuts an unlock fanfare (state already Idle -> no StopSiren); idempotent
            },
            onScreenOn = { vis.onScreenOn() },
        ).also { it.start() }
        // start() does not report the initial state; EnvPort.inCall() samples it per event instead.
        calls.start()
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent) {
        val vis = visibility ?: return
        // FIX6 L-P2: window-list changes usually carry no package, so they are handled before the package check
        // (e.g. a PiP Short closed over the launcher fires no other app's window-state change).
        if (event.eventType == AccessibilityEvent.TYPE_WINDOWS_CHANGED) {
            vis.onWindowsChanged()
            return
        }
        val pkg = event.packageName?.toString() ?: return
        val isWindowChange = event.eventType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED
        val eventClass = event.className?.toString()
        // Personal build: its full-screen activities count as leaving Shorts, like MainActivity.
        val ownScreen = pkg == packageName && eventClass in ShortFormHook.ownScreens
        val className = if (ownScreen) MAIN_ACTIVITY else eventClass
        // §6 pipeline in VisibilityTracker (settings gate, screen-off guard, GoneFilter, throttle, dedup).
        if (vis.onEvent(pkg, isWindowChange, className) && isWindowChange) lastWindowClass[pkg] = className.orEmpty()
    }

    /**
     * [ScreenPort.readWindows] on `getWindows()` (FIX2 L-R3). P2: of every window only the type and the PiP flag are
     * read, plus the root's package for application windows; a window's tree is walked (classifier, debug dump) only
     * when [decide] inspects it, i.e. for enabled target windows. Roots are fetched without prefetching on API 33+
     * ([rootForPackage]), so other apps' nodes are not copied into this process just to read a package name (below 33
     * the framework prefetches part of the tree into its transient cache; nothing of it is used or stored). Every root
     * and window is recycled afterwards.
     */
    private fun readWindows(decide: (List<WindowSnapshot>, (Int) -> TargetWindow) -> ScreenDecision?): ScreenDecision? {
        val infos: List<AccessibilityWindowInfo> = windows
        val roots = arrayOfNulls<AccessibilityNodeInfo>(infos.size)
        try {
            val snapshots = infos.mapIndexed { i, w ->
                val isApplication = w.type == AccessibilityWindowInfo.TYPE_APPLICATION
                val root = if (isApplication) w.rootForPackage()?.also { roots[i] = it } else null
                val pkg = root?.packageName?.toString()
                WindowSnapshot(pkg, isApplication, w.isInPictureInPictureMode)
            }
            val screenBox by lazy { screenBounds() }
            return decide(snapshots) { i ->
                val root = roots[i]
                val pkg = snapshots[i].pkg
                val r = Rect().also { infos[i].getBoundsInScreen(it) }
                TargetWindow(
                    shortForm = root != null && pkg != null && classify(root, pkg),
                    dialogLike = GoneFilter.isDialogLike(Box(r.left, r.top, r.right, r.bottom), screenBox),
                )
            }
        } finally {
            roots.forEach { it?.recycleCompat() }
            infos.forEach { it.recycleCompat() }
        }
    }

    /** [ScreenPort.readActiveRoot] on `rootInActiveWindow` (window list empty); the root is recycled afterwards. */
    private fun readActiveRoot(decide: (String?, (String) -> Boolean) -> ScreenDecision): ScreenDecision {
        val root = rootInActiveWindow
        try {
            return decide(root?.packageName?.toString()) { pkg -> root != null && classify(root, pkg) }
        } finally {
            root?.recycleCompat()
        }
    }

    /** Screen size for [GoneFilter.isDialogLike]: window metrics on API 30+, display metrics otherwise. */
    private fun screenBounds(): Box {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            try {
                val b = (getSystemService(WINDOW_SERVICE) as WindowManager).currentWindowMetrics.bounds
                if (b.width() > 0 && b.height() > 0) return Box(b.left, b.top, b.right, b.bottom)
            } catch (e: RuntimeException) {
                Log.w(TAG, "window metrics unavailable", e)
            }
        }
        val m = resources.displayMetrics
        return Box(0, 0, m.widthPixels, m.heightPixels)
    }

    /** Runs the classifier for target [pkg] on [root] (and the debug dump, D7). */
    private fun classify(root: AccessibilityNodeInfo, pkg: String): Boolean {
        val s = settings
        // D7: debug builds only; P2: opt-in only. Whole-app targets (D9) have nothing to learn: no dump.
        if (BuildConfig.DEBUG && s.debugDump && ShortFormRules.DEFAULT[pkg]?.wholeApp != true) {
            val d = dumper ?: ScreenDumper(this).also { dumper = it }
            d.dump(root, pkg, lastWindowClass[pkg])
        }
        return ShortFormClassifier.isShortForm(pkg, AccessibilityUiNode(root))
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
        rearm = null // FZ5: the shutdown() ScreenOff below is not a real screen off; keep the persisted re-arm
        visibility?.reset() // throttle + checkpoint cancelled; the teardown flush below records the open period
        try {
            controller?.shutdown()
        } finally {
            // Defensive: restore alarm volume, remove overlay window, release sensor (M05 review note).
            siren?.stop()
            overlay?.hide()
            vibration?.cancel()
            steps?.stop()
            timer?.cancel()
            classifyTimer?.cancel()
            checkpointTimer?.cancel()
            screenMonitor?.stop()
            callMonitor?.stop()
            dumper?.shutdown()
            scope?.cancel()
            ServiceStatus.publish(AlertState.Idle)
            val statsRepo = stats
            val statsTracker = tracker
            scope = null
            controller = null
            visibility = null
            classifyTimer = null
            checkpointTimer = null
            screenMonitor = null
            callMonitor = null
            dumper = null
            stats = null
            tracker = null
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

    /**
     * The window's root without prefetching on API 33+ (`getRoot(0)`): only its package is needed unless the window is
     * inspected, and the classifier's `getChild` calls prefetch for themselves. Below 33: the plain root.
     */
    private fun AccessibilityWindowInfo.rootForPackage(): AccessibilityNodeInfo? =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) getRoot(0) else root

    @Suppress("DEPRECATION")
    private fun AccessibilityWindowInfo.recycleCompat() {
        if (Build.VERSION.SDK_INT < 33) recycle()
    }

    /**
     * FZ5 [RearmStore] in app-private SharedPreferences `rearm_guard` (one long: when the re-arm started). Synchronous
     * (commit) so a process death right after the emergency unlock still finds it. Excluded from backup and device
     * transfer (data_extraction_rules, allowBackup=false: P1); no content (P2).
     */
    private class PrefsRearmStore(context: Context) : RearmStore {
        private val prefs = context.applicationContext.getSharedPreferences("rearm_guard", Context.MODE_PRIVATE)
        override fun load(): Long? = if (prefs.contains(KEY_REARM_AT)) prefs.getLong(KEY_REARM_AT, 0L) else null
        override fun save(atMs: Long) = prefs.edit(commit = true) { putLong(KEY_REARM_AT, atMs) }
        override fun clear() = prefs.edit(commit = true) { remove(KEY_REARM_AT) }
    }

    private companion object {
        const val TAG = "ShortsHunterService"
        const val KEY_REARM_AT = "rearm_at_ms"
        const val MAIN_ACTIVITY = "com.shortshunter.app.MainActivity"
    }
}
