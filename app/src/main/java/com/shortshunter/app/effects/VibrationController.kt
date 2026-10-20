package com.shortshunter.app.effects

import android.content.Context
import android.media.AudioAttributes
import android.os.Build
import android.os.VibrationAttributes
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import com.shortshunter.app.alert.VibrationPort

/**
 * [VibrationPort] adapter: [count] pulses of 250 ms on / 150 ms off.
 * Main thread only. No vibrator on the device = every call is a no-op.
 */
class VibrationController(private val context: Context) : VibrationPort {

    private val vibrator: Vibrator? by lazy { resolveVibrator() }

    /** Plays [count] pulses (count <= 0 = no-op). Replaces any running pattern. */
    override fun pulse(count: Int) {
        if (count <= 0) return
        val v = vibrator ?: return
        if (!v.hasVibrator()) return
        val timings = LongArray(count * 2)
        for (i in 0 until count) {
            timings[i * 2] = if (i == 0) 0L else OFF_MS // leading delay, then gaps between pulses
            timings[i * 2 + 1] = ON_MS
        }
        val effect = VibrationEffect.createWaveform(timings, -1)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            v.vibrate(effect, VibrationAttributes.createForUsage(VibrationAttributes.USAGE_ALARM))
        } else {
            // API 26-32: alarm audio attributes so pulses are not suppressed by DND.
            @Suppress("DEPRECATION")
            v.vibrate(effect, AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM).build())
        }
    }

    /** Cancels any ongoing vibration; safe when nothing is playing. */
    override fun cancel() {
        val v = vibrator ?: return
        if (v.hasVibrator()) v.cancel()
    }

    private fun resolveVibrator(): Vibrator? =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            (context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager)?.defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
        }

    private companion object {
        const val ON_MS = 250L
        const val OFF_MS = 150L
    }
}
