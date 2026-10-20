package com.shortshunter.app.env

import java.time.Instant
import java.time.ZoneId

/** Pure helpers for the sleep window (minutes of day, 0..1439). */
object SleepWindow {

    /**
     * Whether [minuteOfDay] falls inside the window [startMinute, endMinute).
     * start == end → false (empty window). start < end → same-day [start, end).
     * start > end → window wraps midnight: [start, 1440) ∪ [0, end).
     */
    fun contains(startMinute: Int, endMinute: Int, minuteOfDay: Int): Boolean = when {
        startMinute == endMinute -> false
        startMinute < endMinute -> minuteOfDay >= startMinute && minuteOfDay < endMinute
        else -> minuteOfDay >= startMinute || minuteOfDay < endMinute
    }

    /** Minute of day (hour * 60 + minute) of the instant [nowMs] in [zone]. */
    fun minuteOfDay(nowMs: Long, zone: ZoneId): Int {
        val t = Instant.ofEpochMilli(nowMs).atZone(zone)
        return t.hour * 60 + t.minute
    }
}
