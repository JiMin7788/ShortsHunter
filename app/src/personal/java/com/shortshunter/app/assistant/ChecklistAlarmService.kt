package com.shortshunter.app.assistant

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import com.shortshunter.app.R
import com.shortshunter.app.effects.VibrationController
import com.shortshunter.app.env.CallStateMonitor
import com.shortshunter.app.settings.SettingsRepository
import java.time.LocalDateTime
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/**
 * Rings (siren and vibration as chosen on the Today tab, [AlarmMode]) until every item whose time has passed is
 * checked, or the day ends. Calls win (P4): silent during a call, on again afterwards. Unlike the Shorts siren it keeps
 * ringing with the screen off, because it is an alarm clock (the owner's request, personal build only).
 */
class ChecklistAlarmService : Service() {

    private val handler = Handler(Looper.getMainLooper())
    private val scope = MainScope()
    private lateinit var store: ChecklistStore
    private lateinit var player: TonePlayer
    private lateinit var vibration: VibrationController
    private lateinit var callMonitor: CallStateMonitor
    private lateinit var wakeLock: PowerManager.WakeLock
    /** The Shorts siren's volume, used until an own alarm volume is chosen; null until loaded. */
    private var sirenVolume: Float? = null

    override fun onCreate() {
        super.onCreate()
        running = true
        store = ChecklistStore.get(this)
        player = TonePlayer(this)
        vibration = VibrationController(this)
        wakeLock = getSystemService(PowerManager::class.java)
            .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "ShortsHunter:checklist")
            .apply { setReferenceCounted(false) }
        callMonitor = CallStateMonitor(this) { inCall -> if (inCall) silence() else beat() }
        callMonitor.start()
        getSystemService(NotificationManager::class.java).createNotificationChannel(
            NotificationChannel(CHANNEL, getString(R.string.checklist_channel), NotificationManager.IMPORTANCE_HIGH)
                .apply { setSound(null, null) }, // the siren is the sound
        )
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        foreground()
        if (store.state.value.ringing(LocalDateTime.now()).isEmpty()) {
            finish()
            return START_NOT_STICKY
        }
        running = true // also when a new alarm arrives between finish() and onDestroy()
        store.ringing = true
        store.lastRangAt = System.currentTimeMillis()
        wakeLock.acquire(WAKE_MS)
        scope.launch {
            sirenVolume = SettingsRepository.get(this@ChecklistAlarmService).settings.first().sirenVolume
            beat()
        }
        scope.launch { store.state.collect { stopWhenChecked() } }
        return START_STICKY
    }

    /** Every few seconds: keeps the CPU awake, the sound and its volume up, and the notification present. */
    private fun beat() {
        handler.removeCallbacksAndMessages(null)
        if (!running || stopWhenChecked()) return
        val fallback = sirenVolume ?: return
        val silenceMs = store.autoSilenceMin * 60_000L
        val silenced = silenceMs > 0 && System.currentTimeMillis() - store.lastRangAt >= silenceMs
        // Several at once: whatever any of them asks for, with the sound of the latest one that has sound.
        val calls = if (silenced) emptyList() else store.state.value.ringing(LocalDateTime.now()).map { it.call }
        val loud = calls.lastOrNull { (it.mode ?: store.alarmMode).sound }
        val pulses = calls.filter { (it.mode ?: store.alarmMode).vibrate }
            .maxOfOrNull { it.pulses.takeIf { n -> n > 0 } ?: store.alarmPulses } ?: 0
        val shown = store.lastShownAt >= store.lastRangAt
        foreground()
        if (!callMonitor.isInCall()) {
            val level = store.alarmVolume.takeIf { it > 0 }?.div(100f) ?: fallback
            if (loud != null) player.start(loud.tone ?: store.alarmTone, level) else player.stop()
            vibration.pulse(pulses)
            if (!shown) openScreen() // retried until it has come up once
        }
        // Screen only: nothing to keep going, so the phone may sleep.
        val quiet = shown && loud == null && pulses == 0
        if (!quiet) wakeLock.acquire(WAKE_MS)
        handler.postDelayed(::beat, if (quiet) QUIET_BEAT_MS else BEAT_MS)
    }

    private fun silence() {
        player.stop()
        vibration.cancel()
    }

    private fun stopWhenChecked(): Boolean {
        if (store.state.value.ringing(LocalDateTime.now()).isNotEmpty()) return false
        finish()
        return true
    }

    private fun finish() {
        running = false
        store.ringing = false
        silence()
        handler.removeCallbacksAndMessages(null)
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onDestroy() {
        running = false
        silence()
        callMonitor.stop()
        handler.removeCallbacksAndMessages(null)
        scope.cancel()
        if (wakeLock.isHeld) wakeLock.release()
        super.onDestroy()
    }

    /**
     * Opens the alarm screen directly, also with the phone locked (it turns the screen on). The full-screen
     * notification alone is not enough: it is only a banner while the phone is in use, and may be denied or delayed.
     * Allowed while our accessibility service is on; otherwise the system ignores it and the notification remains.
     */
    private fun openScreen() {
        try {
            startActivity(ChecklistPopupActivity.intent(this, alarm = true))
        } catch (e: RuntimeException) {
            Log.w(TAG, "alarm screen not opened", e)
        }
    }

    private fun foreground() {
        val type = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
        } else {
            0
        }
        ServiceCompat.startForeground(this, NOTIFICATION_ID, notification(), type)
    }

    private fun notification(): Notification {
        val open = PendingIntent.getActivity(
            this, 1, ChecklistPopupActivity.intent(this, alarm = true),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val names = store.state.value.ringing(LocalDateTime.now()).joinToString(", ") { it.name }
        return NotificationCompat.Builder(this, CHANNEL)
            .setSmallIcon(R.drawable.ic_launcher_monochrome)
            .setContentTitle(getString(R.string.checklist_alarm_title))
            .setContentText(names)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setOngoing(true)
            // Without this Android 12+ may hold a service's notification back for 10 seconds.
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .setOnlyAlertOnce(true)
            .setContentIntent(open)
            .setFullScreenIntent(open, true)
            .build()
    }

    companion object {
        private const val TAG = "ChecklistAlarm"
        private const val CHANNEL = "checklist_alarm"
        private const val NOTIFICATION_ID = 71
        private const val BEAT_MS = 5_000L
        private const val QUIET_BEAT_MS = 60_000L
        private const val WAKE_MS = 15_000L

        /** True while the service exists in this process and has not finished. Main thread. */
        var running = false
            private set
    }
}
