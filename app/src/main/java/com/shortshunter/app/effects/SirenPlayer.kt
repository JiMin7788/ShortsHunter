package com.shortshunter.app.effects

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.MediaPlayer
import android.util.Log
import com.shortshunter.app.R
import com.shortshunter.app.alert.SirenPort
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * [SirenPort] adapter: loops `R.raw.siren` on the alarm stream.
 * D6: while playing, STREAM_ALARM is set to `max(1, round(maxAlarm * volume))`; the previous volume is
 * restored exactly once on [stop] or on start failure. Main thread only; start/stop are idempotent.
 */
class SirenPlayer(private val context: Context) : SirenPort {

    private val audio: AudioManager? =
        context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
    private var player: MediaPlayer? = null
    /** Alarm volume before we changed it; null = nothing to restore. */
    private var savedAlarmVolume: Int? = null

    /** Starts the looping siren at [volume] (0..1). If already playing, only re-applies the volume. */
    override fun start(volume: Float) {
        if (player != null) {
            applyVolume(volume)
            return
        }
        applyVolume(volume)
        var mp: MediaPlayer? = null
        try {
            mp = MediaPlayer()
            mp.setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_ALARM)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build()
            )
            context.resources.openRawResourceFd(R.raw.siren).use { afd ->
                mp.setDataSource(afd.fileDescriptor, afd.startOffset, afd.length)
            }
            mp.isLooping = true
            mp.prepare()
            mp.start()
            player = mp
        } catch (e: Exception) {
            Log.e(TAG, "siren start failed", e)
            try { mp?.release() } catch (_: Exception) {}
            player = null
            restoreVolume()
        }
    }

    /** Stops and releases the player and restores the remembered alarm volume. No-op when idle. */
    override fun stop() {
        player?.let { mp ->
            player = null
            try { mp.stop() } catch (e: IllegalStateException) { Log.w(TAG, "stop", e) }
            mp.release()
        }
        restoreVolume()
    }

    private fun applyVolume(volume: Float) {
        val am = audio ?: return
        try {
            if (savedAlarmVolume == null) savedAlarmVolume = am.getStreamVolume(AudioManager.STREAM_ALARM)
            val maxAlarm = am.getStreamMaxVolume(AudioManager.STREAM_ALARM)
            val target = max(1, (maxAlarm * volume.coerceIn(0f, 1f)).roundToInt())
            am.setStreamVolume(AudioManager.STREAM_ALARM, target, 0)
        } catch (e: SecurityException) {
            Log.w(TAG, "cannot set alarm volume", e)
        }
    }

    private fun restoreVolume() {
        val saved = savedAlarmVolume ?: return
        savedAlarmVolume = null
        try {
            audio?.setStreamVolume(AudioManager.STREAM_ALARM, saved, 0)
        } catch (e: SecurityException) {
            Log.w(TAG, "cannot restore alarm volume", e)
        }
    }

    private companion object {
        const val TAG = "SirenPlayer"
    }
}
