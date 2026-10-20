package com.shortshunter.app.effects

import android.content.Context
import android.media.AudioManager
import android.util.Log

/**
 * Process-wide owner of the user's STREAM_ALARM baseline (D6, P4). Every player that raises the alarm volume
 * (service siren, settings preview) calls [acquire] before and [release] after; the first holder saves the
 * baseline, the last one restores it. The baseline is also persisted synchronously, so a process death during a
 * siren (force stop, crash) is repaired by [restorePending] on the next start (service connect, app launch).
 * Main thread only. Created by the Lead for FIX1 (FINAL_V1 A issue 2/7); owned by M12.
 */
object AlarmVolumeGuard {
    private const val TAG = "AlarmVolumeGuard"
    private const val PREFS = "alarm_guard" // excluded from backup by data_extraction_rules (sharedpref domain)
    private const val KEY_SAVED = "saved_alarm_volume"

    private var holders = 0

    /** Saves the current alarm volume as the baseline when this is the first holder. */
    fun acquire(context: Context, audio: AudioManager) {
        if (holders++ > 0) return
        val prefs = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        // A baseline left by a dead process wins: it is the user's real volume, the current one may be ours.
        if (!prefs.contains(KEY_SAVED)) {
            prefs.edit().putInt(KEY_SAVED, audio.getStreamVolume(AudioManager.STREAM_ALARM)).commit()
        }
    }

    /** Restores and forgets the baseline when the last holder releases. No-op without a matching [acquire]. */
    fun release(context: Context, audio: AudioManager) {
        if (holders == 0) return
        if (--holders > 0) return
        restore(context, audio)
    }

    /** Process start: restores a baseline persisted by a process that died while holding it. */
    fun restorePending(context: Context) {
        if (holders > 0) return
        val audio = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return
        restore(context, audio)
    }

    private fun restore(context: Context, audio: AudioManager) {
        val prefs = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        if (!prefs.contains(KEY_SAVED)) return
        val saved = prefs.getInt(KEY_SAVED, 0)
        try {
            audio.setStreamVolume(AudioManager.STREAM_ALARM, saved, 0)
        } catch (e: SecurityException) {
            Log.w(TAG, "cannot restore alarm volume", e)
        }
        prefs.edit().remove(KEY_SAVED).commit()
    }
}
