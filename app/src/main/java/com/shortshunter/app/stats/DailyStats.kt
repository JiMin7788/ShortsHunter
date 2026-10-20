package com.shortshunter.app.stats

/**
 * On-device counters for one local date (D10). Counts only: no package names, no screen content (P2).
 * Persisted by [StatsRepository] via [StatsMath.encode].
 */
data class DailyStats(
    /** `LocalDate.toEpochDay()` in the system zone. */
    val epochDay: Long,
    /** Shorts became visible (`shortsVisible` false → true). */
    val sessions: Int = 0,
    /** Warning → Idle because of ShortsGone (left during the countdown). */
    val resisted: Int = 0,
    /** Entered `AlertState.Siren`. */
    val sirens: Int = 0,
    /** Step events reduced while in Siren. */
    val stepsWalked: Int = 0,
    /** Siren → Idle via a granted EmergencyUnlock. */
    val emergencyUnlocks: Int = 0,
    /** Total time with `shortsVisible == true`. */
    val watchMs: Long = 0L,
) {
    /** Adds every counter of [d]; keeps this row's [epochDay] (callers group deltas by day, see [StatsMath.apply]). */
    operator fun plus(d: StatsDelta): DailyStats = copy(
        sessions = sessions + d.sessions,
        resisted = resisted + d.resisted,
        sirens = sirens + d.sirens,
        stepsWalked = stepsWalked + d.stepsWalked,
        emergencyUnlocks = emergencyUnlocks + d.emergencyUnlocks,
        watchMs = watchMs + d.watchMs,
    )
}

/** Increment for the [DailyStats] row of [epochDay], produced by [StatsTracker]. */
data class StatsDelta(
    val epochDay: Long,
    val sessions: Int = 0,
    val resisted: Int = 0,
    val sirens: Int = 0,
    val stepsWalked: Int = 0,
    val emergencyUnlocks: Int = 0,
    val watchMs: Long = 0L,
)
