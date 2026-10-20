package com.shortshunter.app.stats

/** Pure helpers over [DailyStats] rows: merge/prune, chart window, streaks (D10), totals and persistence encoding. */
object StatsMath {
    /** Days of history kept (today and the 89 days before it). */
    const val KEEP_DAYS = 90

    /**
     * Rows dated up to this many days after today survive [apply]: a westward time-zone change (up to 26 h) or a
     * clock moved back can move the local date back, and that day's counters must not be lost.
     */
    const val MAX_FUTURE_DAYS = 2

    private const val FIELDS = 7

    /**
     * Merges [deltas] into [days] by `epochDay`. Result: one row per day, ascending, only days in
     * `[todayEpochDay - KEEP_DAYS + 1, todayEpochDay + MAX_FUTURE_DAYS]`: rows older than the kept window are
     * pruned; rows after today (local date moved back) are kept up to [MAX_FUTURE_DAYS]; anything further ahead can
     * only come from a broken clock and is dropped. Duplicate input rows for a day are summed.
     */
    fun apply(days: List<DailyStats>, deltas: List<StatsDelta>, todayEpochDay: Long): List<DailyStats> {
        val oldest = todayEpochDay - KEEP_DAYS + 1
        return (days.map { it.asDelta() } + deltas)
            .filter { it.epochDay in oldest..todayEpochDay + MAX_FUTURE_DAYS }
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
     * between [firstEpochDay] and today are clean; days before [firstEpochDay] never count.
     * Exact only while [days] covers `[firstEpochDay, today]`; with pruned history use the overload that takes the
     * persisted `lastUncleanEpochDay`.
     */
    fun currentStreak(days: List<DailyStats>, todayEpochDay: Long, firstEpochDay: Long): Int =
        currentStreak(days, todayEpochDay, firstEpochDay, lastUncleanEpochDay = null)

    /**
     * Exact current streak beyond the [KEEP_DAYS] window: the streak runs back from today to the latest unclean day,
     * which is the later of the latest unclean row in [days] and [lastUncleanEpochDay] (persisted by
     * [StatsRepository], so it survives pruning), and never before [firstEpochDay]. An unclean day after today
     * ([lastUncleanEpochDay] or a row: the local date moved back after it) means unclean on or after today → 0.
     * A [lastUncleanEpochDay] more than [MAX_FUTURE_DAYS] ahead is a broken-clock value and counts as today.
     */
    fun currentStreak(
        days: List<DailyStats>,
        todayEpochDay: Long,
        firstEpochDay: Long,
        lastUncleanEpochDay: Long?,
    ): Int {
        val unclean = plausibleUnclean(lastUncleanEpochDay, todayEpochDay)
        if (uncleanAfter(todayEpochDay, days, unclean)) return 0
        val stop = listOfNotNull(latestUnclean(unclean, days, todayEpochDay), firstEpochDay - 1).max()
        return clampToInt(todayEpochDay - stop)
    }

    /**
     * Longest run of clean days between [firstEpochDay] and today, days without a row being clean.
     * Exact only while [days] covers `[firstEpochDay, today]`; with pruned history use the overload that takes the
     * persisted values.
     */
    fun bestStreak(days: List<DailyStats>, todayEpochDay: Long, firstEpochDay: Long): Int =
        longestRun(firstEpochDay, todayEpochDay, dirtyDays(days))

    /**
     * Best streak beyond the [KEEP_DAYS] window: the max of [bestStreakEver] (persisted by [StatsRepository]), the
     * exact current streak, and the longest run inside the kept window (rows older than the window are not used).
     * Never less than [currentStreak] with the same arguments.
     */
    fun bestStreak(
        days: List<DailyStats>,
        todayEpochDay: Long,
        firstEpochDay: Long,
        lastUncleanEpochDay: Long?,
        bestStreakEver: Int,
    ): Int {
        val unclean = plausibleUnclean(lastUncleanEpochDay, todayEpochDay)
        val dirty = dirtyDays(days) + listOfNotNull(unclean)
        val windowRun = longestRun(maxOf(firstEpochDay, todayEpochDay - KEEP_DAYS + 1), todayEpochDay, dirty)
        return maxOf(bestStreakEver, currentStreak(days, todayEpochDay, firstEpochDay, unclean), windowRun)
    }

    /**
     * New `bestStreakEver` after [StatsRepository] moved from ([beforeDays], [beforeUnclean]) to ([afterDays],
     * [afterUnclean]) on [todayEpochDay]: the max of [best], the current streak after the change and, when today was
     * still clean before it, the streak that ran until yesterday (a first siren today ends that streak; without this
     * step its length would be lost once its start leaves the kept window). Never raised while [afterUnclean] is
     * after today (local date moved back: today counts as unclean).
     */
    fun bestStreakAfter(
        best: Int,
        beforeDays: List<DailyStats>,
        beforeUnclean: Long?,
        afterDays: List<DailyStats>,
        afterUnclean: Long?,
        todayEpochDay: Long,
        firstEpochDay: Long,
    ): Int {
        val after = plausibleUnclean(afterUnclean, todayEpochDay)
        if (after != null && after > todayEpochDay) return best
        val prev = latestUnclean(beforeUnclean, beforeDays, todayEpochDay)
        val untilYesterday =
            if (prev == null || prev < todayEpochDay) {
                currentStreak(beforeDays, todayEpochDay - 1, firstEpochDay, prev)
            } else {
                0 // today was already unclean: that streak was taken when it ended
            }
        return maxOf(best, untilYesterday, currentStreak(afterDays, todayEpochDay, firstEpochDay, after))
    }

    /**
     * Latest unclean day: the later of [current] and the latest row in [days] on or before [todayEpochDay] that is
     * not clean; null if neither exists. A [current] more than [MAX_FUTURE_DAYS] after today can only come from a
     * broken clock and is clamped to today, so it cannot keep the streak at 0 until that date. Used by
     * [StatsRepository] to keep `lastUncleanEpochDay` (memory and the stored value).
     */
    fun latestUnclean(current: Long?, days: List<DailyStats>, todayEpochDay: Long): Long? =
        listOfNotNull(
            plausibleUnclean(current, todayEpochDay),
            days.filter { !isClean(it) && it.epochDay <= todayEpochDay }.maxOfOrNull { it.epochDay },
        ).maxOrNull()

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

    /**
     * True if [lastUnclean] or an unclean row in [days] is dated after [todayEpochDay] (rows more than
     * [MAX_FUTURE_DAYS] ahead are broken-clock rows that [apply] drops, so they are ignored here too).
     */
    private fun uncleanAfter(todayEpochDay: Long, days: List<DailyStats>, lastUnclean: Long?): Boolean =
        (lastUnclean != null && lastUnclean > todayEpochDay) ||
            days.any { !isClean(it) && it.epochDay in todayEpochDay + 1..todayEpochDay + MAX_FUTURE_DAYS }

    /** [lastUnclean], or today when it is more than [MAX_FUTURE_DAYS] ahead (broken clock). */
    private fun plausibleUnclean(lastUnclean: Long?, todayEpochDay: Long): Long? =
        lastUnclean?.let { if (it > todayEpochDay + MAX_FUTURE_DAYS) todayEpochDay else it }

    /** Longest run of days in [from, to] that are not in [dirty]; 0 if the range is empty. */
    private fun longestRun(from: Long, to: Long, dirty: Set<Long>): Int {
        if (to < from) return 0
        var best = 0L
        var prev = from - 1
        for (d in dirty.filter { it in from..to }.sorted()) {
            best = maxOf(best, d - prev - 1)
            prev = d
        }
        return clampToInt(maxOf(best, to - prev))
    }

    private fun clampToInt(v: Long): Int = v.coerceIn(0L, Int.MAX_VALUE.toLong()).toInt()
}
