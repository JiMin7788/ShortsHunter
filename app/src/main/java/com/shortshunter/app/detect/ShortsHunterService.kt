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
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import java.time.ZoneId

/**
 * The accessibility service (M07): turns accessibility events into ShortsVisible/ShortsGone for
 * [AlertController] and wires all ports and monitors. Pipeline per `01_SYSTEM_ARCHITECTURE.md` §6.
 * Everything runs on the main looper (architecture §2).
 *
 * P2: screen structure is read only to classify; nothing is stored unless debug dump mode is on (D7).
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
    private var tornDown = false

    /** Last classifier result emitted to the controller. */
    private var lastVisible = false
    private var classifyPending = false

    /** Last TYPE_WINDOW_STATE_CHANGED class name per target package (debug dump header only). */
    private val lastWindowClass = HashMap<String, String>()

    private val classifyRunnable = Runnable {
        classifyPending = false
        classifyActiveWindow()
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        if (controller != null) tearDown() // Reconnect without unbind: release the previous wiring first.
        tornDown = false
        val settingsRepo = SettingsRepository.get(this)
        // Obtained early so its async load finishes long before any siren (M04 review note).
        val emergencyLog = EmergencyLogRepository.get(this)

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
        }

        controller = AlertController(
            vib, sir, ovl, stp, tmr, emergencyLog, env,
            config = { settings.toAlertConfig() },
            onError = { Log.w(TAG, "alert effect failed", it) },
        )

        val sc = CoroutineScope(SupervisorJob() + Dispatchers.Main).also { scope = it }
        settingsRepo.settings
            .onEach { settings = it }
            .launchIn(sc)

        screenMonitor = ScreenStateMonitor(
            context = this,
            onScreenOff = {
                main.removeCallbacks(classifyRunnable)
                classifyPending = false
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

        // §6.1 / §6.4: non-target (or toggled-off) package. Only a real window change of another app means
        // "left Shorts"; system UI, the keyboard and our own overlay windows never do, but our MainActivity does.
        if (pkg !in settings.enabledPackages()) {
            if (isWindowChange && !isExemptFromGone(pkg, event.className?.toString())) {
                main.removeCallbacks(classifyRunnable)
                classifyPending = false
                emit(false)
            }
            return
        }

        if (isWindowChange) lastWindowClass[pkg] = event.className?.toString().orEmpty()

        // §6.2: trailing throttle, at most one classification per THROTTLE_MS.
        if (!classifyPending) {
            classifyPending = true
            main.postDelayed(classifyRunnable, THROTTLE_MS)
        }
    }

    private fun classifyActiveWindow() {
        if (controller == null) return
        val root = rootInActiveWindow ?: return
        try {
            val pkg = root.packageName?.toString() ?: return
            // §6.4: system UI / keyboard / own package never emit ShortsGone here. The root carries no activity
            // class, so opening our MainActivity is handled by the event path (TYPE_WINDOW_STATE_CHANGED).
            if (pkg == SYSTEM_UI || pkg == packageName || pkg == currentImePackage()) return
            val s = settings
            if (pkg !in s.enabledPackages()) {
                emit(false)
                return
            }
            if (BuildConfig.DEBUG && s.debugDump) { // D7: debug builds only; P2: opt-in only.
                val d = dumper ?: ScreenDumper(this).also { dumper = it }
                d.dump(root, pkg, lastWindowClass[pkg])
            }
            emit(ShortFormClassifier.isShortForm(pkg, AccessibilityUiNode(root)))
        } finally {
            root.recycleCompat()
        }
    }

    /**
     * §6.4: window-state changes from these never mean "left Shorts": system UI (notification shade), the current
     * keyboard (typing a comment), and our own package except our MainActivity (opening ShortsHunter = leaving).
     */
    private fun isExemptFromGone(pkg: String, className: String?): Boolean = when (pkg) {
        SYSTEM_UI -> true
        packageName -> className != MAIN_ACTIVITY
        else -> pkg == currentImePackage()
    }

    /**
     * Package of the current default keyboard, read fresh on each call so a keyboard switch is picked up
     * (only called for window-state events and throttled classifications). Null if unset or unparsable.
     */
    private fun currentImePackage(): String? {
        val id = try {
            Settings.Secure.getString(contentResolver, Settings.Secure.DEFAULT_INPUT_METHOD)
        } catch (e: SecurityException) {
            null
        } ?: return null
        return ComponentName.unflattenFromString(id)?.packageName
    }

    /** §6.3: forward only changes of the classifier boolean. */
    private fun emit(visible: Boolean) {
        if (visible == lastVisible) return
        lastVisible = visible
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

    /** Stops the alert and releases everything. Idempotent (onUnbind and onDestroy both call it). */
    private fun tearDown() {
        if (tornDown) return
        tornDown = true
        main.removeCallbacks(classifyRunnable)
        classifyPending = false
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
            scope = null
            controller = null
            screenMonitor = null
            callMonitor = null
            dumper = null
            lastVisible = false
        }
    }

    @Suppress("DEPRECATION")
    private fun AccessibilityNodeInfo.recycleCompat() {
        if (Build.VERSION.SDK_INT < 33) recycle()
    }

    private companion object {
        const val TAG = "ShortsHunterService"
        const val SYSTEM_UI = "com.android.systemui"
        const val MAIN_ACTIVITY = "com.shortshunter.app.MainActivity"
        const val THROTTLE_MS = 300L
    }
}
