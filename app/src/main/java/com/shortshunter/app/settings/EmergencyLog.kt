package com.shortshunter.app.settings

import java.time.Instant
import java.time.ZoneId

/** Pure helpers for the emergency-unlock log (epoch-millis timestamps). Persisted by [EmergencyLogRepository]. */
object EmergencyLog {
    private const val DAY_MS = 24L * 60 * 60 * 1000

    /** Number of [entries] that fall on the same local date (in [zone]) as [nowMs]. */
    fun countOnDay(entries: List<Long>, nowMs: Long, zone: ZoneId): Int {
        val today = Instant.ofEpochMilli(nowMs).atZone(zone).toLocalDate()
        return entries.count { Instant.ofEpochMilli(it).atZone(zone).toLocalDate() == today }
    }

    /**
     * Fail-closed daily count (F1): [Int.MAX_VALUE] while the persisted log is not [loaded] yet, so no emergency
     * unlock can be granted on unknown history; otherwise [countOnDay]. Never use this value for display.
     */
    fun usedTodayOrLocked(entries: List<Long>, loaded: Boolean, nowMs: Long, zone: ZoneId): Int =
        if (loaded) countOnDay(entries, nowMs, zone) else Int.MAX_VALUE

    /** Drops entries older than [keepDays] * 24h before [nowMs]; result sorted ascending. */
    fun prune(entries: List<Long>, nowMs: Long, keepDays: Int = 30): List<Long> {
        val cutoff = nowMs - keepDays * DAY_MS
        return entries.filter { it >= cutoff }.sorted()
    }

    /**
     * Union of [stored] (disk) and [memory] entries: deduplicated, [prune]d relative to [nowMs], sorted ascending.
     * Used for the initial load and to re-sync memory after every successful write.
     */
    fun merge(stored: List<Long>, memory: List<Long>, nowMs: Long): List<Long> =
        prune((stored + memory).distinct(), nowMs)

    /** Comma-separated encoding. */
    fun encode(entries: List<Long>): String = entries.joinToString(",")

    /** Tolerant decoding: null/blank → empty; tokens that are not valid longs are skipped. */
    fun decode(raw: String?): List<Long> {
        if (raw.isNullOrBlank()) return emptyList()
        return raw.split(',').mapNotNull { it.trim().toLongOrNull() }
    }
}
