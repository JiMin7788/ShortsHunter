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
 * D6: while playing, STREAM_ALARM is set to [sirenAlarmVolume]. The user's baseline is held through the process-wide
 * [AlarmVolumeGuard] (acquired before the first volume change, released exactly once on [stop] or on start failure),
 * so the service siren and the settings preview share one baseline and a process death is repaired on the next
 * start. Main thread only; start/stop are idempotent.
 */
class SirenPlayer(private val context: Context) : SirenPort {

    private val audio: AudioManager? =
        context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
    private var player: MediaPlayer? = null
    /** True between [AlarmVolumeGuard.acquire] and its single matching release. */
    private var holdsBaseline = false

    /** Starts the looping siren at [volume] (0..1). If already playing, only re-applies the volume. */
    override fun start(volume: Float) {
        if (player != null) {
            applyVolume(volume)
            return
        }
        holdBaseline()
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
            releaseBaseline()
        }
    }

    /** Stops and releases the player and releases the alarm baseline (the last holder restores it). Idempotent. */
    override fun stop() {
        player?.let { mp ->
            player = null
            try { mp.stop() } catch (e: IllegalStateException) { Log.w(TAG, "stop", e) }
            mp.release()
        }
        releaseBaseline()
    }

    private fun holdBaseline() {
        val am = audio ?: return
        if (holdsBaseline) return
        AlarmVolumeGuard.acquire(context, am)
        holdsBaseline = true
    }

    private fun releaseBaseline() {
        val am = audio ?: return
        if (!holdsBaseline) return
        holdsBaseline = false
        AlarmVolumeGuard.release(context, am)
    }

    private fun applyVolume(volume: Float) {
        val am = audio ?: return
        try {
            val target = sirenAlarmVolume(am.getStreamMaxVolume(AudioManager.STREAM_ALARM), volume)
            am.setStreamVolume(AudioManager.STREAM_ALARM, target, 0)
        } catch (e: SecurityException) {
            Log.w(TAG, "cannot set alarm volume", e)
        }
    }

    private companion object {
        const val TAG = "SirenPlayer"
    }
}

/** D6: the STREAM_ALARM index while the siren plays, `max(1, round(maxAlarm * volume))` with [volume] in 0..1. */
internal fun sirenAlarmVolume(maxAlarm: Int, volume: Float): Int =
    max(1, (maxAlarm * volume.coerceIn(0f, 1f)).roundToInt())
