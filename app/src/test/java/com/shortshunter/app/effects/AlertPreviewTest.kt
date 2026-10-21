package com.shortshunter.app.effects

import com.shortshunter.app.alert.SirenPort
import com.shortshunter.app.alert.TimerPort
import com.shortshunter.app.alert.VibrationPort
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * AC4: preview length, stop/restore, double play/stop safety, no pending timer after stop.
 * FINAL_V1 A9 (P4): refused while a call rings or is active, stopped when the audio mode leaves NORMAL while playing.
 */
class AlertPreviewTest {

    private class FakeSiren : SirenPort {
        val calls = mutableListOf<String>()
        var playing = false
        override fun start(volume: Float) { calls += "start($volume)"; playing = true }
        override fun stop() { calls += "stop"; playing = false } // SirenPlayer.stop restores the alarm volume (D6)
        override fun progress(stepsRemaining: Int, totalSteps: Int) { calls += "progress" }
        override fun playUnlock(volume: Float) { calls += "unlock" }
    }

    private class FakeVibration : VibrationPort {
        val calls = mutableListOf<String>()
        override fun pulse(count: Int) { calls += "pulse($count)" }
        override fun cancel() { calls += "cancel" }
    }

    private class FakeTimer : TimerPort {
        var pendingDelay: Long? = null
        var action: (() -> Unit)? = null
        override fun schedule(delayMs: Long, action: () -> Unit) { pendingDelay = delayMs; this.action = action }
        override fun cancel() { pendingDelay = null; action = null }
        fun fire() { val a = action; pendingDelay = null; action = null; a?.invoke() }
    }

    private class FakeAudioMode : AudioModePort {
        var normal = true
        var onChange: (() -> Unit)? = null
        var watches = 0
        override fun isNormal(): Boolean = normal
        override fun watch(onChange: () -> Unit) { watches++; this.onChange = onChange }
        override fun unwatch() { onChange = null }
        /** The system reports a mode change (API 31+ listener). */
        fun change(normal: Boolean) { this.normal = normal; onChange?.invoke() }
    }

    private val siren = FakeSiren()
    private val vibration = FakeVibration()
    private val timer = FakeTimer()
    private val audioMode = FakeAudioMode()
    private val preview = AlertPreview(siren, vibration, timer, audioMode)

    @Test
    fun play_startsSirenAndVibration_andSchedulesStopAfter3s() {
        preview.play(0.7f, 3)
        assertTrue(preview.isPlaying.value)
        assertEquals(listOf("start(0.7)"), siren.calls)
        assertEquals(listOf("pulse(3)"), vibration.calls)
        assertEquals(3_000L, timer.pendingDelay)
        assertEquals(AlertPreview.PREVIEW_MS, timer.pendingDelay)
    }

    @Test
    fun autoStop_stopsSirenAndVibration() {
        preview.play(1f, 2)
        timer.fire()
        assertFalse(preview.isPlaying.value)
        assertFalse(siren.playing)
        assertEquals(listOf("start(1.0)", "stop"), siren.calls)
        assertEquals(listOf("pulse(2)", "cancel"), vibration.calls)
        assertNull(timer.pendingDelay)
    }

    @Test
    fun stop_cancelsTimer_andIsIdempotent() {
        preview.play(1f, 0)
        preview.stop()
        preview.stop()
        assertFalse(preview.isPlaying.value)
        assertNull(timer.pendingDelay)
        assertEquals(listOf("start(1.0)", "stop"), siren.calls) // restored exactly once
        assertEquals(listOf("pulse(0)", "cancel"), vibration.calls)
    }

    @Test
    fun stopWhenIdle_doesNothing() {
        preview.stop()
        assertTrue(siren.calls.isEmpty())
        assertTrue(vibration.calls.isEmpty())
        assertFalse(preview.isPlaying.value)
    }

    @Test
    fun playWhilePlaying_restartsCleanly() {
        preview.play(0.5f, 1)
        preview.play(0.9f, 4)
        assertTrue(preview.isPlaying.value)
        assertEquals(listOf("start(0.5)", "stop", "start(0.9)"), siren.calls)
        assertEquals(listOf("pulse(1)", "cancel", "pulse(4)"), vibration.calls)
        assertEquals(3_000L, timer.pendingDelay) // a fresh 3 s window
        timer.fire()
        assertFalse(siren.playing)
        assertFalse(preview.isPlaying.value)
    }

    // ---- A9: calls always win (P4) ----

    @Test
    fun play_duringCall_isRefused() {
        audioMode.normal = false // ringing heads-up on an unlocked phone: the activity is not stopped
        preview.play(1f, 3)
        assertFalse(preview.isPlaying.value)
        assertTrue(siren.calls.isEmpty())
        assertTrue(vibration.calls.isEmpty())
        assertNull(timer.pendingDelay)
        assertNull(audioMode.onChange)
    }

    @Test
    fun callStartsWhilePlaying_stopsAtOnce() {
        preview.play(1f, 3)
        assertNotNull(audioMode.onChange) // watching only while playing
        audioMode.change(normal = false)
        assertFalse(preview.isPlaying.value)
        assertEquals(listOf("start(1.0)", "stop"), siren.calls)
        assertEquals(listOf("pulse(3)", "cancel"), vibration.calls)
        assertNull(timer.pendingDelay)
        assertNull(audioMode.onChange) // listener removed
    }

    @Test
    fun modeChangeBackToNormal_keepsPlaying() {
        preview.play(1f, 0)
        audioMode.change(normal = true)
        assertTrue(preview.isPlaying.value)
        assertEquals(listOf("start(1.0)"), siren.calls)
    }

    @Test
    fun stopAndAutoStop_removeTheModeListener() {
        preview.play(1f, 0)
        preview.stop()
        assertNull(audioMode.onChange)
        preview.play(1f, 0)
        timer.fire()
        assertNull(audioMode.onChange)
        assertEquals(2, audioMode.watches)
    }

    @Test
    fun playAfterCallEnded_works() {
        audioMode.normal = false
        preview.play(0.5f, 1)
        audioMode.normal = true
        preview.play(0.5f, 1)
        assertTrue(preview.isPlaying.value)
        assertEquals(listOf("start(0.5)"), siren.calls)
    }

    // ---- E2 audio-mode rule ----

    @Test
    fun isCallAudioMode_anyRealModeOtherThanNormal() {
        assertFalse(isCallAudioMode(0)) // MODE_NORMAL
        assertTrue(isCallAudioMode(1)) // MODE_RINGTONE
        assertTrue(isCallAudioMode(2)) // MODE_IN_CALL
        assertTrue(isCallAudioMode(3)) // MODE_IN_COMMUNICATION
        assertTrue(isCallAudioMode(4)) // MODE_CALL_SCREENING
        assertTrue(isCallAudioMode(42)) // unknown OEM / future mode
        assertFalse(isCallAudioMode(-1)) // MODE_CURRENT
        assertFalse(isCallAudioMode(-2)) // MODE_INVALID
    }

    @Test
    fun fs1_previewNeverChangesSpeedOrPlaysTheUnlockSound() {
        preview.play(0.6f, 1)
        preview.play(0.6f, 1)
        timer.fire()
        preview.stop()
        assertEquals(listOf("start(0.6)", "stop", "start(0.6)", "stop"), siren.calls)
    }
}
