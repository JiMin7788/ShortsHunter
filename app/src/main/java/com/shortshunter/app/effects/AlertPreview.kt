package com.shortshunter.app.effects

import android.content.Context
import android.media.AudioManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import com.shortshunter.app.alert.SirenPort
import com.shortshunter.app.alert.TimerPort
import com.shortshunter.app.alert.VibrationPort
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Plays the real siren loop (D15: no intro, speed 1.0, never the unlock sound) + vibration pattern for [PREVIEW_MS]
 * so the user can check volume (F7). Main thread.
 *
 * Uses [SirenPlayer] (D6: alarm volume set while playing, restored on stop; the baseline is shared with the service
 * siren through [AlarmVolumeGuard]) and [VibrationController]. State is exposed as a kotlinx [StateFlow]
 * ([isPlaying]) so Compose can `collectAsState()` it.
 *
 * P4: a call always wins. An incoming call on an unlocked phone is only a heads-up and does not stop the activity, so
 * the preview itself refuses to [play] while `AudioManager.mode` is not NORMAL and, on API 31+, stops as soon as the
 * mode leaves NORMAL while playing (below API 31 the mode is checked on [play] only; the preview lasts 3 s).
 *
 * Hosts must call [stop] both when the screen leaves composition (`DisposableEffect` onDispose) and on
 * `Lifecycle.Event.ON_STOP` (e.g. `LifecycleEventEffect(Lifecycle.Event.ON_STOP) { preview.stop() }`): screen-off and
 * leaving the app stop the activity without disposing the composition, and P4 says screen-off always silences the app.
 */
class AlertPreview internal constructor(
    private val siren: SirenPort,
    private val vibration: VibrationPort,
    private val timer: TimerPort,
    private val audioMode: AudioModePort,
) {
    /** Uses the application context, so holding an instance never leaks an Activity. */
    constructor(context: Context) : this(
        SirenPlayer(context.applicationContext, withIntro = false), // D15: loop only, speed 1.0
        VibrationController(context.applicationContext),
        MainLooperTimer(),
        AudioModeWatcher(context.applicationContext),
    )

    private val playing = MutableStateFlow(false)

    /** True from [play] until [stop] or the automatic stop after [PREVIEW_MS]. */
    val isPlaying: StateFlow<Boolean> = playing.asStateFlow()

    /**
     * Starts the siren at [volume] (0..1) and [vibrationCount] pulses (0 = no vibration) and schedules the automatic
     * stop after [PREVIEW_MS]. Restarts from the beginning if already playing. Does nothing (stays stopped) while a
     * call is ringing or active (P4).
     */
    fun play(volume: Float, vibrationCount: Int) {
        stop()
        if (!audioMode.isNormal()) return
        playing.value = true
        audioMode.watch { if (!audioMode.isNormal()) stop() }
        siren.start(volume)
        vibration.pulse(vibrationCount)
        timer.schedule(PREVIEW_MS) { stop() }
    }

    /** Stops sound and vibration and cancels the pending auto-stop. Idempotent; restores the alarm volume (D6). */
    fun stop() {
        timer.cancel()
        if (!playing.value) return
        playing.value = false
        audioMode.unwatch()
        siren.stop()
        vibration.cancel()
    }

    companion object {
        /** Preview length in ms (F7). */
        const val PREVIEW_MS = 3_000L
    }
}

/** The audio mode as far as the preview needs it (P4: a call silences the preview). Main thread. */
internal interface AudioModePort {
    /** True when no call is ringing or active ([isCallAudioMode] is false for the current mode). */
    fun isNormal(): Boolean

    /** Calls [onChange] on the main thread on every mode change until [unwatch] (API 31+; no-op below). */
    fun watch(onChange: () -> Unit)

    /** Removes the [watch] listener; idempotent. */
    fun unwatch()
}

/** E2 (as in the service's call monitor): any real mode other than NORMAL; negative values are not modes. */
internal fun isCallAudioMode(mode: Int): Boolean = mode != AudioManager.MODE_NORMAL && mode >= 0

/** [AudioModePort] on [AudioManager]: mode-changed listener on API 31+; below 31 only [isNormal] is sampled. */
private class AudioModeWatcher(private val context: Context) : AudioModePort {
    private val audio = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager

    /** Holds an AudioManager.OnModeChangedListener (API 31+); typed Any to keep the class loadable below 31. */
    private var listener: Any? = null

    override fun isNormal(): Boolean = audio?.let { !isCallAudioMode(it.mode) } ?: true

    override fun watch(onChange: () -> Unit) {
        unwatch()
        val am = audio ?: return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val l = AudioManager.OnModeChangedListener { onChange() }
            am.addOnModeChangedListener(context.mainExecutor, l)
            listener = l
        }
    }

    override fun unwatch() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val l = listener as? AudioManager.OnModeChangedListener
            if (l != null) audio?.removeOnModeChangedListener(l)
        }
        listener = null
    }
}

/** Single-slot [TimerPort] on the main looper; [cancel] removes the pending callback (no leak after [stop]). */
private class MainLooperTimer : TimerPort {
    private val handler = Handler(Looper.getMainLooper())
    private var pending: Runnable? = null

    override fun schedule(delayMs: Long, action: () -> Unit) {
        cancel()
        val r = Runnable {
            pending = null
            action()
        }
        pending = r
        handler.postDelayed(r, delayMs)
    }

    override fun cancel() {
        pending?.let { handler.removeCallbacks(it) }
        pending = null
    }
}
