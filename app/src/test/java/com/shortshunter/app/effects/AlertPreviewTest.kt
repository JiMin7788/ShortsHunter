package com.shortshunter.app.effects

import com.shortshunter.app.alert.SirenPort
import com.shortshunter.app.alert.TimerPort
import com.shortshunter.app.alert.VibrationPort
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** AC4: preview length, stop/restore, double play/stop safety, no pending timer after stop. */
class AlertPreviewTest {

    private class FakeSiren : SirenPort {
        val calls = mutableListOf<String>()
        var playing = false
        override fun start(volume: Float) { calls += "start($volume)"; playing = true }
        override fun stop() { calls += "stop"; playing = false } // SirenPlayer.stop restores the alarm volume (D6)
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

    private val siren = FakeSiren()
    private val vibration = FakeVibration()
    private val timer = FakeTimer()
    private val preview = AlertPreview(siren, vibration, timer)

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
}
