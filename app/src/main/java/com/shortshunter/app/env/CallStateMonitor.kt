package com.shortshunter.app.env

import android.content.Context
import android.media.AudioManager
import android.os.Build
import android.os.Handler
import android.os.Looper

/**
 * Detects an ongoing/ringing call from [AudioManager.getMode] (no phone permission needed).
 * API 31+: mode-changed listener; below: 1000 ms polling on the main looper.
 * [onChange] fires only when the in-call boolean changes. Main thread only; [start]/[stop] idempotent.
 */
class CallStateMonitor(
    private val context: Context,
    private val onChange: (inCall: Boolean) -> Unit,
) {
    private val audio: AudioManager = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    private val handler = Handler(Looper.getMainLooper())
    private var started = false
    private var last = false

    /** Holds an AudioManager.OnModeChangedListener (API 31+); typed Any to keep the class loadable below 31. */
    private var modeListener: Any? = null

    private val poll = object : Runnable {
        override fun run() {
            dispatch()
            handler.postDelayed(this, POLL_MS)
        }
    }

    /** True if the current audio mode indicates a ringing or active call/communication. */
    fun isInCall(): Boolean = isCallMode(audio.mode)

    /** Starts observing; no-op if already started. */
    fun start() {
        if (started) return
        started = true
        last = isInCall()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val l = AudioManager.OnModeChangedListener { dispatch() }
            audio.addOnModeChangedListener(context.mainExecutor, l)
            modeListener = l
        } else {
            handler.postDelayed(poll, POLL_MS)
        }
    }

    /** Stops observing and removes the listener / pending callbacks; no-op if not started. */
    fun stop() {
        if (!started) return
        started = false
        handler.removeCallbacks(poll)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val l = modeListener as? AudioManager.OnModeChangedListener
            if (l != null) audio.removeOnModeChangedListener(l)
        }
        modeListener = null
    }

    private fun dispatch() {
        if (!started) return
        val now = isInCall()
        if (now != last) {
            last = now
            onChange(now)
        }
    }

    private fun isCallMode(mode: Int): Boolean {
        if (mode == AudioManager.MODE_RINGTONE ||
            mode == AudioManager.MODE_IN_CALL ||
            mode == AudioManager.MODE_IN_COMMUNICATION
        ) return true
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R &&
            mode == AudioManager.MODE_CALL_SCREENING
        ) return true
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            (mode == AudioManager.MODE_CALL_REDIRECT || mode == AudioManager.MODE_COMMUNICATION_REDIRECT)
        ) return true
        return false
    }

    private companion object {
        const val POLL_MS = 1_000L
    }
}
