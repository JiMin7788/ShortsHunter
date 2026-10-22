package com.shortshunter.app.effects

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.MediaPlayer
import android.media.PlaybackParams
import android.util.Log
import com.shortshunter.app.R
import com.shortshunter.app.alert.SirenPort
import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.random.Random

/**
 * [SirenPort] adapter on the alarm stream (D6, D15, `docs/06_SOUND.md`).
 *
 * - [start]: `R.raw.siren_intro` once (only if [withIntro] and `R.bool.siren_intro_enabled`), then `R.raw.siren`
 *   looped gaplessly ([MediaPlayer.setNextMediaPlayer]); with [withIntro] = false (settings preview) the loop only.
 *   An intro that cannot be prepared falls back to the loop. FIX7: the loop starts at a random cue
 *   ([sirenStartOffsetMs]), drawn anew on every [start]; a loop shorter than 10 s (one cue) starts at 0.
 * - [progress]: speed = pitch = [sirenPlaybackSpeed] on the loop player; remembered while the intro plays (setting
 *   [PlaybackParams] on a prepared player would start it) and applied when the loop takes over.
 * - [playUnlock]: stops the siren, then plays `R.raw.siren_unlock` once (only if `R.bool.siren_unlock_enabled`); a
 *   later [start] or [stop] cuts it.
 *
 * D6: while anything plays, STREAM_ALARM is set to [sirenAlarmVolume]. The user's baseline is held through the
 * process-wide [AlarmVolumeGuard]: acquired before the first volume change and released exactly once — for the siren
 * on [stop] or a start failure, for the unlock sound on its completion or error or when a [start]/[stop] cuts it — so
 * the service siren and the settings preview share one baseline and a process death is repaired on the next start.
 * The siren and the unlock sound never play at the same time, so one hold flag covers both.
 *
 * Main thread only (players are created on the main looper, so their callbacks arrive there too); [start] and [stop]
 * are idempotent; every player is released on every path.
 */
class SirenPlayer(
    private val context: Context,
    private val withIntro: Boolean = true,
) : SirenPort {

    private val audio: AudioManager? =
        context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
    /** Plays once before [loop]; non-null only until it completes. */
    private var intro: MediaPlayer? = null
    /** The looping siren, started by [intro] (setNextMediaPlayer) or directly. Non-null while a siren runs. */
    private var loop: MediaPlayer? = null
    /** The one-shot unlock sound; never non-null together with [intro] / [loop]. */
    private var unlock: MediaPlayer? = null
    /** Loop playback speed (= pitch) from [progress]; reset to 1.0 for every new siren. */
    private var speed = 1f
    /** True between [AlarmVolumeGuard.acquire] and its single matching release. */
    private var holdsBaseline = false

    /**
     * Starts the siren at [volume] (0..1), cutting a playing unlock sound. If the siren already runs, only re-applies
     * the volume. The loop is sought to a random cue ([sirenStartOffsetMs]) before it is chained or started; the
     * intro plays only when [withIntro] and `R.bool.siren_intro_enabled` (FIX7, `docs/06_SOUND.md`).
     */
    override fun start(volume: Float) {
        if (loop != null) {
            applyVolume(volume)
            return
        }
        stopUnlock()
        speed = 1f
        holdBaseline()
        applyVolume(volume)
        val l = try {
            prepared(R.raw.siren, looping = true)
        } catch (e: Exception) {
            Log.e(TAG, "siren start failed", e)
            releaseBaseline()
            return
        }
        loop = l
        // Safety net: a device that drops isLooping after setNextMediaPlayer would otherwise go silent.
        l.setOnCompletionListener { done -> if (loop === done) restartLoop(done) }
        seekToRandomCue(l)
        val introEnabled = withIntro && context.resources.getBoolean(R.bool.siren_intro_enabled)
        intro = if (introEnabled) prepareIntro(l) else null
        try {
            (intro ?: l).start()
        } catch (e: IllegalStateException) {
            Log.e(TAG, "siren start failed", e)
            stop()
        }
    }

    /** Stops and releases every player and releases the alarm baseline (the last holder restores it). Idempotent. */
    override fun stop() {
        val players = listOfNotNull(intro, loop, unlock)
        intro = null
        loop = null
        unlock = null
        players.forEach(::halt)
        releaseBaseline()
    }

    /** D15: slows the loop and drops its pitch as steps are walked ([sirenPlaybackSpeed]). No-op without a siren. */
    override fun progress(stepsRemaining: Int, totalSteps: Int) {
        val l = loop ?: return
        speed = sirenPlaybackSpeed(stepsRemaining, totalSteps)
        if (intro == null) applySpeed(l) // during the intro: applied by onIntroDone
    }

    /**
     * D15: stops the siren (its hold is released, restoring the alarm volume), then plays the unlock sound once at
     * [volume] on the alarm stream under a new hold, released on completion or error or when [start]/[stop] cuts it.
     * FIX7: with `R.bool.siren_unlock_enabled` false (ko) only the stop happens — no hold, no volume change, no player.
     */
    override fun playUnlock(volume: Float) {
        stop()
        if (!context.resources.getBoolean(R.bool.siren_unlock_enabled)) return
        holdBaseline()
        applyVolume(volume)
        val mp = try {
            prepared(R.raw.siren_unlock, looping = false)
        } catch (e: Exception) {
            Log.e(TAG, "unlock sound failed", e)
            releaseBaseline()
            return
        }
        unlock = mp
        mp.setOnCompletionListener { done -> if (unlock === done) stopUnlock() }
        mp.setOnErrorListener { failed, what, extra ->
            Log.w(TAG, "unlock sound error $what/$extra")
            if (unlock === failed) stopUnlock()
            true // handled: no completion callback follows
        }
        try {
            mp.start()
        } catch (e: IllegalStateException) {
            Log.e(TAG, "unlock sound failed", e)
            stopUnlock()
        }
    }

    /** The intro chained to [next] (gapless), or null (logged) when it cannot be prepared: the loop plays alone. */
    private fun prepareIntro(next: MediaPlayer): MediaPlayer? {
        val mp = try {
            prepared(R.raw.siren_intro, looping = false)
        } catch (e: Exception) {
            Log.w(TAG, "siren intro unavailable, looping only", e)
            return null
        }
        return try {
            mp.setNextMediaPlayer(next)
            mp.setOnCompletionListener { done -> if (intro === done) onIntroDone(done) }
            mp
        } catch (e: Exception) {
            Log.w(TAG, "siren intro unavailable, looping only", e)
            halt(mp)
            null
        }
    }

    /**
     * The intro ended — or failed: without an error listener MediaPlayer reports completion after an error. Releases
     * it, makes sure the loop runs (setNextMediaPlayer starts it before this callback; started here if that did not
     * happen) and applies a speed remembered during the intro.
     */
    private fun onIntroDone(done: MediaPlayer) {
        intro = null
        halt(done)
        val l = loop ?: return
        try {
            if (!l.isPlaying) l.start()
        } catch (e: IllegalStateException) {
            Log.e(TAG, "siren loop failed after intro", e)
            stop()
            return
        }
        if (speed != 1f) applySpeed(l)
    }

    /**
     * FIX7: seeks the prepared, not yet started loop to [sirenStartOffsetMs]; nothing to do at 0. A seek that throws
     * is logged and the loop starts at 0.
     */
    private fun seekToRandomCue(l: MediaPlayer) {
        try {
            val ms = sirenStartOffsetMs(l.duration, Random.Default)
            if (ms > 0) l.seekTo(ms.toLong(), MediaPlayer.SEEK_CLOSEST)
        } catch (e: Exception) {
            Log.w(TAG, "siren cue seek failed, starting at 0", e)
        }
    }

    /**
     * The loop completed although it should loop (a device ignoring isLooping on a next player, or an error, which
     * reports completion without an error listener): restart it from 0 (not a random cue) with the current speed. A
     * player that cannot restart (error state) is left as before; [stop] releases it.
     */
    private fun restartLoop(l: MediaPlayer) {
        try {
            l.seekTo(0)
            l.start()
        } catch (e: IllegalStateException) {
            Log.e(TAG, "siren loop restart failed", e)
            return
        }
        if (speed != 1f) applySpeed(l)
    }

    /** Stops and releases the unlock player and its baseline hold. No-op when no unlock sound is active. */
    private fun stopUnlock() {
        val mp = unlock ?: return
        unlock = null
        halt(mp)
        releaseBaseline()
    }

    private fun applySpeed(mp: MediaPlayer) {
        try {
            mp.playbackParams = PlaybackParams().setSpeed(speed).setPitch(speed)
        } catch (e: Exception) { // IllegalState / IllegalArgument (rate not supported): keep the current rate
            Log.w(TAG, "cannot set siren speed $speed", e)
        }
    }

    /** A prepared alarm-stream player for [resId]; the half-built player is released if anything throws. */
    private fun prepared(resId: Int, looping: Boolean): MediaPlayer {
        val mp = MediaPlayer()
        try {
            mp.setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_ALARM)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build()
            )
            context.resources.openRawResourceFd(resId).use { afd ->
                mp.setDataSource(afd.fileDescriptor, afd.startOffset, afd.length)
            }
            mp.isLooping = looping
            mp.prepare()
            return mp
        } catch (e: Exception) {
            mp.release()
            throw e
        }
    }

    /** Stops (when the state allows) and releases [mp]. Never throws. */
    private fun halt(mp: MediaPlayer) {
        try { mp.stop() } catch (e: IllegalStateException) { Log.w(TAG, "stop", e) }
        try { mp.release() } catch (e: Exception) { Log.w(TAG, "release", e) }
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

/** D15: the slowest loop speed (= pitch factor), reached once every step is walked. */
internal const val SIREN_MIN_SPEED = 0.62f

/**
 * D15: loop speed (= pitch) for the walking progress, `1.0 − 0.38 × walked / total` with
 * `walked = total − stepsRemaining` clamped to `0..total`; 1.0 when [totalSteps] ≤ 0. Always in [SIREN_MIN_SPEED]..1.0.
 */
internal fun sirenPlaybackSpeed(stepsRemaining: Int, totalSteps: Int): Float {
    if (totalSteps <= 0) return 1f
    val walked = (totalSteps.toLong() - stepsRemaining).coerceIn(0L, totalSteps.toLong())
    return (1f - (1f - SIREN_MIN_SPEED) * walked / totalSteps).coerceIn(SIREN_MIN_SPEED, 1f)
}

/** FIX7: length of one cue slot in a loop (`docs/06_SOUND.md` cue rule); a word starts right after every multiple. */
internal const val SIREN_CUE_MS = 5000

/**
 * FIX7: where a new siren loop starts, `random.nextInt(cues) × SIREN_CUE_MS` with `cues = durationMs / SIREN_CUE_MS`;
 * 0 when there is at most one cue (a loop shorter than 10 s, or an unknown / negative duration).
 */
internal fun sirenStartOffsetMs(durationMs: Int, random: Random): Int {
    val cues = durationMs / SIREN_CUE_MS
    if (cues <= 1) return 0
    return random.nextInt(cues) * SIREN_CUE_MS
}
