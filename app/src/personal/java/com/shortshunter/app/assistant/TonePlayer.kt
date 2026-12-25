package com.shortshunter.app.assistant

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.MediaPlayer
import android.net.Uri
import android.util.Log
import com.shortshunter.app.effects.AlarmVolumeGuard
import com.shortshunter.app.effects.SirenPlayer
import com.shortshunter.app.effects.sirenAlarmVolume

/**
 * Alarm sound: the app's siren, or a sound picked on the phone (looped on the alarm stream at the same volume rules,
 * D6). A picked sound that cannot be played (deleted, not readable) falls back to the siren. Main thread only.
 */
class TonePlayer(private val context: Context, withIntro: Boolean = true) {
    private val audio = context.getSystemService(AudioManager::class.java)
    private val siren = SirenPlayer(context, withIntro)
    private var player: MediaPlayer? = null
    private var playing: String? = null
    private val broken = mutableSetOf<String>()

    /** Starts or continues [tone] (a content URI, null = the siren) at [volume] 0..1. */
    fun start(tone: String?, volume: Float) {
        if (tone == null || tone in broken || !startTone(tone, volume)) {
            stopTone()
            siren.start(volume)
        }
    }

    fun stop() {
        siren.stop()
        stopTone()
    }

    private fun startTone(tone: String, volume: Float): Boolean {
        siren.stop()
        if (playing != tone) {
            stopTone()
            val mp = MediaPlayer()
            try {
                mp.setAudioAttributes(
                    AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build(),
                )
                mp.setDataSource(context, Uri.parse(tone))
                mp.isLooping = true
                mp.setOnErrorListener { failed, _, _ ->
                    if (player === failed) stopTone()
                    broken += tone
                    true
                }
                mp.prepare()
            } catch (e: Exception) { // IO, Security, IllegalArgument, IllegalState: all mean "not playable"
                Log.w("TonePlayer", "alarm sound not playable, using the siren", e)
                mp.release()
                broken += tone
                return false
            }
            AlarmVolumeGuard.acquire(context, audio)
            player = mp
            playing = tone
            applyVolume(volume)
            mp.start()
        } else {
            applyVolume(volume)
        }
        return true
    }

    private fun applyVolume(volume: Float) {
        try {
            val target = sirenAlarmVolume(audio.getStreamMaxVolume(AudioManager.STREAM_ALARM), volume)
            audio.setStreamVolume(AudioManager.STREAM_ALARM, target, 0)
        } catch (e: SecurityException) {
            Log.w("TonePlayer", "cannot set alarm volume", e)
        }
    }

    private fun stopTone() {
        val mp = player ?: return
        player = null
        playing = null
        mp.release()
        AlarmVolumeGuard.release(context, audio)
    }
}
