package com.shortshunter.app.effects

import android.content.Context
import android.content.SharedPreferences
import android.media.AudioManager
import android.util.Log
import androidx.core.content.edit

/**
 * Process-wide owner of the user's STREAM_ALARM baseline (D6, P4). Every player that raises the alarm volume
 * (service siren, settings preview — both through [SirenPlayer]) calls [acquire] before and [release] after; the
 * first holder saves the baseline, the last one restores it, so overlapping players never overwrite each other's
 * baseline. The baseline is also persisted synchronously before the volume changes, so a process death during a
 * siren (force stop, crash) is repaired by [restorePending] on the next start (service connect, app launch) or by
 * the next [acquire]. Main thread only. Logic in [AlarmBaseline] (pure, tested).
 */
object AlarmVolumeGuard {
    private const val TAG = "AlarmVolumeGuard"
    private const val PREFS = "alarm_guard" // excluded from backup by data_extraction_rules (sharedpref domain)
    private const val KEY_SAVED = "saved_alarm_volume"

    private val baseline = AlarmBaseline()

    /** Saves the current alarm volume as the baseline when this is the first holder. */
    fun acquire(context: Context, audio: AudioManager) {
        baseline.acquire(PrefsStore(context), AlarmStreamOf(audio))
    }

    /** Restores and forgets the baseline when the last holder releases. No-op without a matching [acquire]. */
    fun release(context: Context, audio: AudioManager) {
        baseline.release(PrefsStore(context), AlarmStreamOf(audio))
    }

    /** Process start: restores a baseline persisted by a process that died while holding it. No-op while held. */
    fun restorePending(context: Context) {
        val audio = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return
        baseline.restorePending(PrefsStore(context), AlarmStreamOf(audio))
    }

    /** Synchronous (commit) writes: the baseline must be on disk before the alarm volume changes. */
    private class PrefsStore(context: Context) : BaselineStore {
        private val prefs: SharedPreferences =
            context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

        override fun read(): Int? = if (prefs.contains(KEY_SAVED)) prefs.getInt(KEY_SAVED, 0) else null
        override fun write(volume: Int) = prefs.edit(commit = true) { putInt(KEY_SAVED, volume) }
        override fun clear() = prefs.edit(commit = true) { remove(KEY_SAVED) }
    }

    private class AlarmStreamOf(private val audio: AudioManager) : AlarmStream {
        override fun volume(): Int = audio.getStreamVolume(AudioManager.STREAM_ALARM)
        override fun setVolume(volume: Int) {
            try {
                audio.setStreamVolume(AudioManager.STREAM_ALARM, volume, 0)
            } catch (e: SecurityException) {
                Log.w(TAG, "cannot restore alarm volume", e)
            }
        }
    }
}

/** Persistent slot for the saved alarm volume (survives a process death). */
internal interface BaselineStore {
    /** The persisted baseline, or null when none is pending. */
    fun read(): Int?
    fun write(volume: Int)
    fun clear()
}

/** The STREAM_ALARM volume. */
internal interface AlarmStream {
    fun volume(): Int
    fun setVolume(volume: Int)
}

/**
 * Pure holder/persist logic behind [AlarmVolumeGuard]. The first [acquire] takes the baseline — a persisted value
 * left by a dead process wins (the current volume may be the one that process set), else the current volume, which
 * is persisted — and keeps it in memory too, so a failed write never loses it. The last [release] restores it and
 * clears the store. [restorePending] repairs a persisted baseline while nothing holds it.
 */
internal class AlarmBaseline {
    /** Players currently holding the raised alarm volume. */
    var holders: Int = 0
        private set
    private var saved: Int? = null

    fun acquire(store: BaselineStore, stream: AlarmStream) {
        if (holders++ > 0) return
        saved = store.read() ?: stream.volume().also { store.write(it) }
    }

    fun release(store: BaselineStore, stream: AlarmStream) {
        if (holders == 0) return
        if (--holders > 0) return
        saved?.let { stream.setVolume(it) }
        saved = null
        store.clear()
    }

    fun restorePending(store: BaselineStore, stream: AlarmStream) {
        if (holders > 0) return
        val volume = store.read() ?: return
        stream.setVolume(volume)
        store.clear()
    }
}
