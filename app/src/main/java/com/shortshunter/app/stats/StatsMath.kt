package com.shortshunter.app.stats

/** Pure helpers over [DailyStats] rows: merge/prune, chart window, streaks (D10), totals and persistence encoding. */
object StatsMath {
    /** Days of history kept (today and the 89 days before it). */
    const val KEEP_DAYS = 90

    private const val FIELDS = 7

    /**
     * Merges [deltas] into [days] by `epochDay`. Result: one row per day, ascending, only days in
     * `[todayEpochDay - KEEP_DAYS + 1, todayEpochDay]` (older rows are pruned; rows after today can only come from
     * a clock that was wrong and are dropped too). Duplicate input rows for a day are summed.
     */
    fun apply(days: List<DailyStats>, deltas: List<StatsDelta>, todayEpochDay: Long): List<DailyStats> {
        val oldest = todayEpochDay - KEEP_DAYS + 1
        return (days.map { it.asDelta() } + deltas)
            .filter { it.epochDay in oldest..todayEpochDay }
            .groupBy { it.epochDay }
            .map { (day, ds) -> ds.fold(DailyStats(day)) { acc, d -> acc + d } }
            .sortedBy { it.epochDay }
    }

    /** Exactly [n] rows (empty if n <= 0) ending at [todayEpochDay], oldest first; days without a row are zero rows. */
    fun lastNDays(days: List<DailyStats>, todayEpochDay: Long, n: Int): List<DailyStats> {
        if (n <= 0) return emptyList()
        val byDay = days.associateBy { it.epochDay }
        return (todayEpochDay - n + 1..todayEpochDay).map { byDay[it] ?: DailyStats(it) }
    }

    /** D10: a day is clean when it had no siren and no emergency unlock. */
    fun isClean(d: DailyStats): Boolean = d.sirens == 0 && d.emergencyUnlocks == 0

    /**
     * Consecutive clean days ending today (today counts if clean so far; 0 if today is not clean). Days with no row
     * between [firstEpochDay] and today are clean; days before [firstEpochDay] never count. Days older than the
     * [KEEP_DAYS] window never count either: their rows are pruned, so a missing row there may hide a siren day
     * (the streak is therefore at most [KEEP_DAYS]).
     */
    fun currentStreak(days: List<DailyStats>, todayEpochDay: Long, firstEpochDay: Long): Int {
        val dirty = dirtyDays(days)
        val start = countFrom(todayEpochDay, firstEpochDay)
        var day = todayEpochDay
        var streak = 0
        while (day >= start && day !in dirty) {
            streak++
            day--
        }
        return streak
    }

    /** Longest run of clean days between `max(firstEpochDay, todayEpochDay - KEEP_DAYS + 1)` and today. */
    fun bestStreak(days: List<DailyStats>, todayEpochDay: Long, firstEpochDay: Long): Int {
        val dirty = dirtyDays(days)
        var best = 0
        var run = 0
        for (day in countFrom(todayEpochDay, firstEpochDay)..todayEpochDay) {
            if (day in dirty) {
                run = 0
            } else {
                run++
                best = maxOf(best, run)
            }
        }
        return best
    }

    /** Sum of every counter over [days]; `epochDay = -1`. */
    fun totals(days: List<DailyStats>): DailyStats =
        days.fold(DailyStats(epochDay = -1)) { acc, d -> acc + d.asDelta() }

    /**
     * `epochDay,sessions,resisted,sirens,stepsWalked,emergencyUnlocks,watchMs` per row, rows joined by `;`.
     * Only these numeric fields are stored (D10).
     */
    fun encode(days: List<DailyStats>): String = days.joinToString(";") {
        listOf(it.epochDay, it.sessions, it.resisted, it.sirens, it.stepsWalked, it.emergencyUnlocks, it.watchMs)
            .joinToString(",")
    }

    /**
     * Tolerant decoding: null/blank → empty; rows with the wrong field count, non-numbers or negative counts are
     * skipped.
     */
    fun decode(raw: String?): List<DailyStats> {
        if (raw.isNullOrBlank()) return emptyList()
        return raw.split(';').mapNotNull(::decodeRow)
    }

    private fun decodeRow(token: String): DailyStats? {
        val f = token.split(',').map { it.trim() }
        if (f.size != FIELDS) return null
        val day = f[0].toLongOrNull() ?: return null
        val counts = f.subList(1, FIELDS - 1).map { s -> s.toIntOrNull()?.takeIf { it >= 0 } ?: return null }
        val watchMs = f[FIELDS - 1].toLongOrNull()?.takeIf { it >= 0 } ?: return null
        return DailyStats(day, counts[0], counts[1], counts[2], counts[3], counts[4], watchMs)
    }

    private fun DailyStats.asDelta() =
        StatsDelta(epochDay, sessions, resisted, sirens, stepsWalked, emergencyUnlocks, watchMs)

    private fun dirtyDays(days: List<DailyStats>): Set<Long> =
        days.filterNot(::isClean).mapTo(HashSet()) { it.epochDay }

    /** First day a streak may include: never before [firstEpochDay], never outside the kept window. */
    private fun countFrom(todayEpochDay: Long, firstEpochDay: Long): Long =
        maxOf(firstEpochDay, todayEpochDay - KEEP_DAYS + 1)
}
