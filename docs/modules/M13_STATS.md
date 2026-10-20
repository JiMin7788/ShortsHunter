# M13 — Stats & streaks (pure tier + DataStore)

Wave 5. Goals: G1 (F5 stats, streaks), G6 (D10: counts only). M16 (service) and M17 (UI) code against §API.

## Owned files
`stats/DailyStats.kt`, `stats/StatsTracker.kt`, `stats/StatsMath.kt`, `stats/StatsRepository.kt`,
tests `stats/StatsTrackerTest.kt`, `stats/StatsMathTest.kt` (paths under `app/src/{main,test}/java/com/shortshunter/app/`).

## Inputs (read-only)
`alert/AlertContracts.kt` (AlertSnapshot, AlertState, AlertEvent), `alert/AlertStateMachine.kt` (to understand
which transitions happen), `settings/EmergencyLogRepository.kt` (DataStore pattern to copy).

## API (exact — M16/M17 depend on it)
```kotlin
// DailyStats.kt (pure)
data class DailyStats(
    val epochDay: Long,            // LocalDate.toEpochDay() in the system zone
    val sessions: Int = 0,         // Shorts became visible (shortsVisible false → true)
    val resisted: Int = 0,         // Warning → Idle because of ShortsGone (left during the countdown)
    val sirens: Int = 0,           // entered AlertState.Siren
    val stepsWalked: Int = 0,      // Step events reduced while in Siren
    val emergencyUnlocks: Int = 0, // Siren → Idle via a granted EmergencyUnlock
    val watchMs: Long = 0L,        // total time with shortsVisible == true
) { operator fun plus(d: StatsDelta): DailyStats }

data class StatsDelta(
    val epochDay: Long, val sessions: Int = 0, val resisted: Int = 0, val sirens: Int = 0,
    val stepsWalked: Int = 0, val emergencyUnlocks: Int = 0, val watchMs: Long = 0L,
)

// StatsTracker.kt (pure, main thread, one instance per service connection)
class StatsTracker(private val zone: () -> ZoneId = { ZoneId.systemDefault() }) {
    /** Deltas caused by one reduced event. Watch time is emitted when a visible period ends, split at local midnight. */
    fun onTransition(prev: AlertSnapshot, event: AlertEvent, next: AlertSnapshot, nowMs: Long): List<StatsDelta>
    /** Watch time of the still-open visible period that falls on today's local date (0 if none). */
    fun openSessionMs(nowMs: Long): Long
    /** Closes an open visible period at [nowMs] (service teardown); returns its watch deltas. */
    fun flush(nowMs: Long): List<StatsDelta>
    /** M16 L3: records the open period up to [nowMs] and reopens it at [nowMs] (60 s checkpoint while visible). */
    fun checkpoint(nowMs: Long): List<StatsDelta>
}

// StatsMath.kt (pure)
object StatsMath {
    const val KEEP_DAYS = 90
    fun apply(days: List<DailyStats>, deltas: List<StatsDelta>, todayEpochDay: Long): List<DailyStats> // merged, ascending, pruned to KEEP_DAYS
    fun lastNDays(days: List<DailyStats>, todayEpochDay: Long, n: Int): List<DailyStats>  // exactly n, oldest first, gaps = zero rows
    fun isClean(d: DailyStats): Boolean = d.sirens == 0 && d.emergencyUnlocks == 0
    /** Consecutive clean days ending today (today counts if clean so far; 0 if today is not clean). Days with no row
     *  between [firstEpochDay] and today are clean; days before [firstEpochDay] never count. */
    fun currentStreak(days: List<DailyStats>, todayEpochDay: Long, firstEpochDay: Long): Int
    fun bestStreak(days: List<DailyStats>, todayEpochDay: Long, firstEpochDay: Long): Int
    fun totals(days: List<DailyStats>): DailyStats   // epochDay = -1, sums
    fun encode(days: List<DailyStats>): String; fun decode(raw: String?): List<DailyStats> // tolerant, like EmergencyLog
}

// StatsRepository.kt (androidx/kotlinx tier, singleton like EmergencyLogRepository)
class StatsRepository private constructor(context: Context) {
    val days: StateFlow<List<DailyStats>>     // ascending, ≤ KEEP_DAYS rows
    val firstEpochDay: StateFlow<Long?>       // first day ShortsHunter ran (persisted once; null until loaded)
    val loaded: StateFlow<Boolean>
    fun add(deltas: List<StatsDelta>)          // main thread: memory first (synchronous), persistence coalesced
    fun today(nowMs: Long): DailyStats         // from memory; zero row if none
    fun flush()                                // persist pending changes now (service teardown)
    companion object { fun get(context: Context): StatsRepository }
}
```

## Recording rules (StatsTracker)
- `sessions` +1 when `!prev.shortsVisible && next.shortsVisible`.
- `resisted` +1 when `prev.state is Warning && event == ShortsGone && next.state == Idle`.
- `sirens` +1 when `prev.state !is Siren && next.state is Siren`.
- `stepsWalked` +1 when `prev.state is Siren && event == Step`.
- `emergencyUnlocks` +1 when `prev.state is Siren && event == EmergencyUnlock && next.state == Idle`.
- Watch period starts at `nowMs` when visible becomes true, ends when it becomes false (ShortsGone, ScreenOff) or on
  `flush`. A period crossing local midnight is split into one `watchMs` delta per day.
- All counters go to `epochDay` of `nowMs` in `zone()`. No package names, no screen content (D10, P2).

## Persistence rules (StatsRepository)
- DataStore Preferences file `stats`, one string key for days (StatsMath.encode) and one long key for first day.
- At most one DataStore write per 2 s (coalesce on `Dispatchers.Main` with a delayed job); `flush()` writes now.
  Reads served from memory. Merge with deltas added before the initial load finishes (like EmergencyLogRepository).
- `firstEpochDay` is set on the first `add` (or first load if missing) and never moves later.

## Lead decisions (2026-10-21, after attempt 1)
- Q1 A siren that starts again in the same step (D3 re-detect in strict mode / zero delay: Siren → Siren) counts as a
  new siren — accepted.
- Q2 Streaks must stay exact beyond the 90-day window (design = function). Amendment: `StatsRepository` also persists
  `lastUncleanEpochDay: Long?` (latest day with a siren or emergency unlock, updated by `add`) and
  `bestStreakEver: Int` (max of itself and the current streak, updated on `add` and on load). Expose
  `val lastUncleanEpochDay: StateFlow<Long?>` and `val bestStreakEver: StateFlow<Int>`. `StatsMath` gets
  `currentStreak(days, todayEpochDay, firstEpochDay, lastUncleanEpochDay: Long?)` (overload; uses the persisted value
  when it is older than the window) and `bestStreak(..., bestStreakEver: Int)` returning the max. Both are plain
  counters (D10/AC7 still hold: no content, no package names).
- Q3 (for M16) free time is fail-closed until `StatsRepository.loaded` (allowance left = 0 before load).

## Acceptance criteria
- AC1 Each recording rule has a test built from real `AlertStateMachine.reduce` transitions (not hand-made
  snapshots only): warning→leave (resisted), warning→siren (sirens), 3 steps (stepsWalked 3), emergency (1),
  strict re-detect, ScreenOff closing a watch period.
- AC2 Watch time: visible 10:00:00 → gone 10:05:00 = 300 000 ms; 23:59 → 00:01 split 60 000 + 60 000 on two days;
  `openSessionMs` returns only today's part; `flush` closes the period once (second flush = empty).
- AC3 `apply` merges by day, keeps ascending order, prunes > 90 days; `lastNDays` fills gaps with zero rows.
- AC4 Streak: clean today + 2 clean days = 3; today with a siren = 0; missing rows are clean; days before
  `firstEpochDay` don't count; `bestStreak` over a history with two runs returns the longer; a 120-day streak
  (first day 120 days ago, only clean rows in the window, `lastUncleanEpochDay` null or older) = 120 and best ≥ 120.
- AC5 `encode`/`decode` round-trip; malformed tokens skipped; null/blank → empty.
- AC6 Repository write coalescing + early-add merge reviewed in code (androidx tier; runtime row for persistence
  across process restart).
- AC7 Nothing stored besides the fields above (Reviewer greps).
- AC8 `local_verify.sh` green.

## Out of scope
UI (M17), service wiring (M16).
