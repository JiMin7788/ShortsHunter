package com.shortshunter.app.effects

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * FINAL_V1 A2 / A8 (L-A2): one process-wide STREAM_ALARM baseline — first holder saves (persisted before the volume
 * changes), last holder restores, a baseline left by a dead process is repaired; plus the D6 siren volume formula.
 */
class AlarmVolumeGuardTest {

    /** SharedPreferences stand-in; survives a "process death" (a new [AlarmBaseline]). */
    private class FakeStore(var value: Int? = null, private val dropWrites: Boolean = false) : BaselineStore {
        override fun read(): Int? = value
        override fun write(volume: Int) { if (!dropWrites) value = volume }
        override fun clear() { value = null }
    }

    private class FakeStream(var level: Int) : AlarmStream {
        val sets = mutableListOf<Int>()
        override fun volume(): Int = level
        override fun setVolume(volume: Int) { sets += volume; level = volume }
    }

    /** What SirenPlayer does around the guard: acquire, then raise the volume. */
    private fun AlarmBaseline.play(store: FakeStore, stream: FakeStream, sirenVolume: Int) {
        acquire(store, stream)
        stream.setVolume(sirenVolume)
    }

    @Test
    fun singleHolder_persistsBaselineBeforeRaising_restoresAndClearsOnRelease() {
        val store = FakeStore()
        val stream = FakeStream(2)
        val guard = AlarmBaseline()
        guard.acquire(store, stream)
        assertEquals(2, store.value) // on disk before the volume changes
        stream.setVolume(7)
        guard.release(store, stream)
        assertEquals(2, stream.level)
        assertNull(store.value)
        assertEquals(0, guard.holders)
    }

    @Test
    fun previewThenServiceSiren_overlapping_restoresTheUsersVolumeOnlyAtTheLastRelease() {
        val store = FakeStore()
        val stream = FakeStream(2)
        val guard = AlarmBaseline()
        guard.play(store, stream, 4) // settings preview
        guard.play(store, stream, 7) // service siren starts while the preview plays (multi-window)
        assertEquals(2, store.value) // the preview's volume never became the baseline
        guard.release(store, stream) // preview stops
        assertEquals(7, stream.level) // siren still playing: nothing restored yet
        assertEquals(2, store.value)
        guard.release(store, stream) // siren stops
        assertEquals(2, stream.level)
        assertNull(store.value)
    }

    @Test
    fun serviceSirenThenPreview_releasedInStartOrder_restoresTheUsersVolume() {
        val store = FakeStore()
        val stream = FakeStream(3)
        val guard = AlarmBaseline()
        guard.play(store, stream, 7)
        guard.play(store, stream, 4)
        guard.release(store, stream) // siren first
        guard.release(store, stream) // then the preview
        assertEquals(3, stream.level)
        assertNull(store.value)
    }

    @Test
    fun processDeathWhileHolding_restorePendingOnNextStartRepairsAndClears() {
        val store = FakeStore()
        val stream = FakeStream(2)
        AlarmBaseline().play(store, stream, 7) // force stop: no release ever runs
        assertEquals(7, stream.level)
        val next = AlarmBaseline() // new process
        next.restorePending(store, stream) // service connect / app launch
        assertEquals(2, stream.level)
        assertNull(store.value)
        next.restorePending(store, stream) // nothing pending any more
        assertEquals(listOf(7, 2), stream.sets)
    }

    @Test
    fun processDeath_thenSirenBeforeRestorePending_persistedBaselineWinsOverCurrentVolume() {
        val store = FakeStore()
        val stream = FakeStream(2)
        AlarmBaseline().play(store, stream, 7) // dies at 7
        val next = AlarmBaseline()
        next.play(store, stream, 5) // current 7 is ours, not the user's
        assertEquals(2, store.value)
        next.release(store, stream)
        assertEquals(2, stream.level)
        assertNull(store.value)
    }

    @Test
    fun restorePending_isSkippedWhileHeld() {
        val store = FakeStore()
        val stream = FakeStream(2)
        val guard = AlarmBaseline()
        guard.play(store, stream, 7)
        guard.restorePending(store, stream) // e.g. MainActivity created during a siren in the same process
        assertEquals(7, stream.level)
        assertEquals(2, store.value)
    }

    @Test
    fun restorePending_withNothingPending_leavesTheVolumeAlone() {
        val stream = FakeStream(4)
        AlarmBaseline().restorePending(FakeStore(), stream)
        assertTrue(stream.sets.isEmpty())
    }

    @Test
    fun releaseWithoutAcquire_andExtraRelease_areNoOps() {
        val store = FakeStore()
        val stream = FakeStream(2)
        val guard = AlarmBaseline()
        guard.release(store, stream)
        assertTrue(stream.sets.isEmpty())
        guard.play(store, stream, 6)
        guard.release(store, stream)
        guard.release(store, stream)
        assertEquals(listOf(6, 2), stream.sets) // restored exactly once
        assertEquals(0, guard.holders)
    }

    @Test
    fun failedPersist_stillRestoresFromMemory() {
        val store = FakeStore(dropWrites = true)
        val stream = FakeStream(2)
        val guard = AlarmBaseline()
        guard.play(store, stream, 7)
        guard.release(store, stream)
        assertEquals(2, stream.level)
    }

    @Test
    fun newSirenAfterFullRelease_takesTheCurrentVolumeAsTheNewBaseline() {
        val store = FakeStore()
        val stream = FakeStream(2)
        val guard = AlarmBaseline()
        guard.play(store, stream, 7)
        guard.release(store, stream)
        stream.level = 5 // the user changed the alarm volume later
        guard.play(store, stream, 7)
        assertEquals(5, store.value)
        guard.release(store, stream)
        assertEquals(5, stream.level)
    }

    // ---- D6 siren volume ----

    @Test
    fun sirenAlarmVolume_isRoundedShareOfMax_atLeastOne() {
        assertEquals(7, sirenAlarmVolume(7, 1f))
        assertEquals(4, sirenAlarmVolume(7, 0.5f)) // 3.5 rounds up
        assertEquals(1, sirenAlarmVolume(7, 0f)) // never silent
        assertEquals(7, sirenAlarmVolume(7, 1.5f)) // clamped
        assertEquals(1, sirenAlarmVolume(7, -1f))
    }
}
