package com.shortshunter.app.env

import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SleepWindowTest {
    private fun m(h: Int, min: Int) = h * 60 + min

    @Test
    fun sameDayWindowIsHalfOpen() {
        val s = m(13, 0); val e = m(15, 0)
        assertFalse(SleepWindow.contains(s, e, m(12, 59)))
        assertTrue(SleepWindow.contains(s, e, m(13, 0)))
        assertTrue(SleepWindow.contains(s, e, m(14, 59)))
        assertFalse(SleepWindow.contains(s, e, m(15, 0)))
        assertFalse(SleepWindow.contains(s, e, m(23, 0)))
    }

    @Test
    fun midnightWrap() {
        val s = m(23, 0); val e = m(7, 0)
        assertTrue(SleepWindow.contains(s, e, m(23, 0)))
        assertTrue(SleepWindow.contains(s, e, m(23, 59)))
        assertTrue(SleepWindow.contains(s, e, 0))
        assertTrue(SleepWindow.contains(s, e, m(6, 59)))
        assertFalse(SleepWindow.contains(s, e, m(7, 0)))
        assertFalse(SleepWindow.contains(s, e, m(12, 0)))
        assertFalse(SleepWindow.contains(s, e, m(22, 59)))
    }

    @Test
    fun startEqualsEndIsEmpty() {
        for (x in listOf(0, m(7, 0), m(23, 59))) {
            assertFalse(SleepWindow.contains(m(7, 0), m(7, 0), x))
            assertFalse(SleepWindow.contains(0, 0, x))
        }
    }

    @Test
    fun dayBoundaries() {
        // Window starting at midnight.
        assertTrue(SleepWindow.contains(0, m(6, 0), 0))
        assertFalse(SleepWindow.contains(0, m(6, 0), m(23, 59)))
        // Window ending at 23:59 excludes 23:59.
        assertTrue(SleepWindow.contains(m(22, 0), m(23, 59), m(23, 58)))
        assertFalse(SleepWindow.contains(m(22, 0), m(23, 59), m(23, 59)))
        // Wrap ending at 00:01 includes only 00:00 after midnight.
        assertTrue(SleepWindow.contains(m(23, 0), 1, 0))
        assertFalse(SleepWindow.contains(m(23, 0), 1, 1))
    }

    @Test
    fun minuteOfDaySeoulVsUtc() {
        // 2024-01-01T15:30:00Z == 2024-01-02T00:30 in Asia/Seoul (UTC+9).
        val ms = 1_704_123_000_000L
        assertEquals(m(15, 30), SleepWindow.minuteOfDay(ms, ZoneId.of("UTC")))
        assertEquals(m(0, 30), SleepWindow.minuteOfDay(ms, ZoneId.of("Asia/Seoul")))
    }

    @Test
    fun minuteOfDayEpochAndSecondsTruncated() {
        assertEquals(0, SleepWindow.minuteOfDay(0L, ZoneId.of("UTC")))
        assertEquals(m(9, 0), SleepWindow.minuteOfDay(59_999L, ZoneId.of("Asia/Seoul")))
    }
}
