package com.shortshunter.app.settings

import com.shortshunter.app.alert.AlertConfig
import com.shortshunter.app.alert.AlertEffect
import com.shortshunter.app.alert.AlertEnv
import com.shortshunter.app.alert.AlertEvent
import com.shortshunter.app.alert.AlertSnapshot
import com.shortshunter.app.alert.AlertState
import com.shortshunter.app.alert.AlertStateMachine
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.ZoneId
import java.time.ZonedDateTime

class EmergencyLogTest {

    private val seoul = ZoneId.of("Asia/Seoul")
    private val day = 24L * 60 * 60 * 1000

    private fun seoulMs(y: Int, mo: Int, d: Int, h: Int, mi: Int, s: Int = 0): Long =
        ZonedDateTime.of(y, mo, d, h, mi, s, 0, seoul).toInstant().toEpochMilli()

    @Test
    fun countOnDayRespectsSeoulMidnight() {
        val beforeMidnight = seoulMs(2026, 10, 20, 23, 59, 59)
        val atMidnight = seoulMs(2026, 10, 21, 0, 0, 0)
        val morning = seoulMs(2026, 10, 21, 8, 0)
        // 08:59 KST = 23:59 UTC previous day: same Seoul day as `morning` but different UTC date.
        val lateUtc = seoulMs(2026, 10, 21, 8, 59)
        val nextDay = seoulMs(2026, 10, 22, 0, 0)
        val entries = listOf(beforeMidnight, atMidnight, morning, lateUtc, nextDay)
        assertEquals(3, EmergencyLog.countOnDay(entries, seoulMs(2026, 10, 21, 12, 0), seoul))
        assertEquals(1, EmergencyLog.countOnDay(entries, seoulMs(2026, 10, 20, 0, 0), seoul))
        assertEquals(1, EmergencyLog.countOnDay(entries, nextDay, seoul))
    }

    @Test
    fun countOnDayDiffersFromUtc() {
        // 09:30 KST (00:30 UTC) and 08:30 KST (23:30 UTC previous day): same Seoul date, different UTC dates.
        val a = seoulMs(2026, 10, 21, 8, 30)
        val b = seoulMs(2026, 10, 21, 9, 30)
        assertEquals(2, EmergencyLog.countOnDay(listOf(a, b), b, seoul))
        assertEquals(1, EmergencyLog.countOnDay(listOf(a, b), b, ZoneId.of("UTC")))
    }

    @Test
    fun countOnDayEmpty() {
        assertEquals(0, EmergencyLog.countOnDay(emptyList(), 0L, seoul))
    }

    @Test
    fun pruneDropsOlderThan30DaysAndSorts() {
        val now = 100 * day
        val exactlyCutoff = now - 30 * day
        val tooOld = exactlyCutoff - 1
        val recent = now - day
        assertEquals(listOf(exactlyCutoff, recent, now), EmergencyLog.prune(listOf(now, tooOld, recent, exactlyCutoff), now))
    }

    @Test
    fun pruneCustomKeepDays() {
        val now = 10 * day
        assertEquals(listOf(now - day, now), EmergencyLog.prune(listOf(now, now - day, now - 2 * day), now, keepDays = 1))
    }

    @Test
    fun encodeDecodeRoundTrip() {
        val entries = listOf(1L, 1_700_000_000_000L, 1_800_000_000_123L)
        assertEquals("1,1700000000000,1800000000123", EmergencyLog.encode(entries))
        assertEquals(entries, EmergencyLog.decode(EmergencyLog.encode(entries)))
        assertEquals(emptyList<Long>(), EmergencyLog.decode(EmergencyLog.encode(emptyList())))
    }

    @Test
    fun decodeToleratesGarbage() {
        assertEquals(emptyList<Long>(), EmergencyLog.decode(null))
        assertEquals(emptyList<Long>(), EmergencyLog.decode(""))
        assertEquals(emptyList<Long>(), EmergencyLog.decode("   "))
        assertEquals(listOf(5L, 7L), EmergencyLog.decode("5,abc,, 7 ,1.5,99999999999999999999,"))
    }

    // ==== M14 AC11: fail-closed before load ====

    @Test
    fun m14ac11_usedTodayOrLockedIsMaxWhileNotLoaded() {
        val now = seoulMs(2026, 10, 21, 12, 0)
        assertEquals(Int.MAX_VALUE, EmergencyLog.usedTodayOrLocked(emptyList(), loaded = false, now, seoul))
        assertEquals(Int.MAX_VALUE, EmergencyLog.usedTodayOrLocked(listOf(now), loaded = false, now, seoul))
    }

    @Test
    fun m14ac11_usedTodayOrLockedCountsWhenLoaded() {
        val now = seoulMs(2026, 10, 21, 12, 0)
        val entries = listOf(seoulMs(2026, 10, 20, 23, 0), seoulMs(2026, 10, 21, 8, 0), seoulMs(2026, 10, 21, 11, 0))
        assertEquals(0, EmergencyLog.usedTodayOrLocked(emptyList(), loaded = true, now, seoul))
        assertEquals(2, EmergencyLog.usedTodayOrLocked(entries, loaded = true, now, seoul))
        assertEquals(EmergencyLog.countOnDay(entries, now, seoul), EmergencyLog.usedTodayOrLocked(entries, true, now, seoul))
    }

    @Test
    fun m14ac11_notLoadedRejectsEmergencyUnlockInStateMachine() {
        val now = seoulMs(2026, 10, 21, 12, 0)
        val siren = AlertSnapshot(AlertState.Siren(10), shortsVisible = true)
        fun unlock(loaded: Boolean) = AlertStateMachine.reduce(
            siren,
            AlertEvent.EmergencyUnlock,
            AlertEnv(now, inSleepWindow = false, inCall = false,
                emergencyUsedToday = EmergencyLog.usedTodayOrLocked(emptyList(), loaded, now, seoul)),
            AlertConfig(),
        )
        val locked = unlock(loaded = false)
        assertEquals(siren, locked.snapshot)
        assertEquals(listOf<AlertEffect>(AlertEffect.EmergencyRejected), locked.effects)
        assertEquals(AlertState.Idle, unlock(loaded = true).snapshot.state)
    }

    // ==== M14 follow-up (M13 review): merge / re-sync after write ====

    @Test
    fun mergeUnionsDedupesSortsAndPrunes() {
        val now = 100 * day
        val stored = listOf(now - day, now - 40 * day, now - 2 * day)
        val memory = listOf(now, now - day)
        assertEquals(listOf(now - 2 * day, now - day, now), EmergencyLog.merge(stored, memory, now))
        assertEquals(listOf(now - 2 * day, now - day), EmergencyLog.merge(stored, emptyList(), now))
        assertEquals(listOf(now - day, now), EmergencyLog.merge(emptyList(), memory, now))
        assertEquals(emptyList<Long>(), EmergencyLog.merge(emptyList(), emptyList(), now))
    }

    @Test
    fun resyncAfterFailedInitialReadRestoresStoredHistory() {
        // Initial read failed: memory only has the new unlock; disk (after the write) has two earlier ones too.
        val first = seoulMs(2026, 10, 21, 8, 0)
        val second = seoulMs(2026, 10, 21, 9, 0)
        val now = seoulMs(2026, 10, 21, 12, 0)
        val memory = listOf(now)
        val onDisk = listOf(first, second, now)
        assertEquals(1, EmergencyLog.usedTodayOrLocked(memory, loaded = true, now, seoul))
        val resynced = EmergencyLog.merge(onDisk, memory, now)
        assertEquals(listOf(first, second, now), resynced)
        assertEquals(3, EmergencyLog.usedTodayOrLocked(resynced, loaded = true, now, seoul))
    }
}
