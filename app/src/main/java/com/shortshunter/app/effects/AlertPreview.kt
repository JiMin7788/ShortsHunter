package com.shortshunter.app.effects

import android.content.Context
import android.os.Handler
import android.os.Looper
import com.shortshunter.app.alert.SirenPort
import com.shortshunter.app.alert.TimerPort
import com.shortshunter.app.alert.VibrationPort
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Plays the real siren + vibration pattern for [PREVIEW_MS] so the user can check volume (F7). Main thread.
 *
 * Uses the unchanged [SirenPlayer] (D6: alarm volume set while playing, restored on stop) and
 * [VibrationController]. State is exposed as a kotlinx [StateFlow] ([isPlaying]) so Compose can
 * `collectAsState()` it.
 *
 * Hosts must call [stop] both when the screen leaves composition (`DisposableEffect` onDispose) and on
 * `Lifecycle.Event.ON_STOP` (e.g. `LifecycleEventEffect(Lifecycle.Event.ON_STOP) { preview.stop() }`): screen-off or
 * an incoming call stops the activity without disposing the composition, and P4 says those always silence the app.
 */
class AlertPreview internal constructor(
    private val siren: SirenPort,
    private val vibration: VibrationPort,
    private val timer: TimerPort,
) {
    /** Uses the application context, so holding an instance never leaks an Activity. */
    constructor(context: Context) : this(
        SirenPlayer(context.applicationContext),
        VibrationController(context.applicationContext),
        MainLooperTimer(),
    )

    private val playing = MutableStateFlow(false)

    /** True from [play] until [stop] or the automatic stop after [PREVIEW_MS]. */
    val isPlaying: StateFlow<Boolean> = playing.asStateFlow()

    /**
     * Starts the siren at [volume] (0..1) and [vibrationCount] pulses (0 = no vibration) and schedules the automatic
     * stop after [PREVIEW_MS]. Restarts from the beginning if already playing.
     */
    fun play(volume: Float, vibrationCount: Int) {
        stop()
        playing.value = true
        siren.start(volume)
        vibration.pulse(vibrationCount)
        timer.schedule(PREVIEW_MS) { stop() }
    }

    /** Stops sound and vibration and cancels the pending auto-stop. Idempotent; restores the alarm volume (D6). */
    fun stop() {
        timer.cancel()
        if (!playing.value) return
        playing.value = false
        siren.stop()
        vibration.cancel()
    }

    companion object {
        /** Preview length in ms (F7). */
        const val PREVIEW_MS = 3_000L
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
