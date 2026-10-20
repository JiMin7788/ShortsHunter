package com.shortshunter.app.stats

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.io.IOException
import java.time.Instant
import java.time.ZoneId

private val Context.statsStore: DataStore<Preferences> by preferencesDataStore(
    name = "stats",
    // A corrupt file would make every later edit fail; start from empty instead so persistence keeps working.
    corruptionHandler = ReplaceFileCorruptionHandler { emptyPreferences() },
)

/**
 * Daily stats (D10) persisted in DataStore file `stats`. Stored keys, all plain numbers: `days` (string,
 * [StatsMath.encode]), `first_day` (long), `last_unclean_day` (long), `best_streak` (int). Nothing else is stored.
 * Reads are served from memory; [add] updates memory synchronously and persistence is coalesced to at most one
 * DataStore write per [WRITE_DELAY_MS]; [flush] writes now. Main-thread use only (architecture §2).
 */
class StatsRepository private constructor(context: Context) {

    private val store: DataStore<Preferences> = context.statsStore
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val _days = MutableStateFlow<List<DailyStats>>(emptyList())
    private val _firstEpochDay = MutableStateFlow<Long?>(null)
    private val _lastUncleanEpochDay = MutableStateFlow<Long?>(null)
    private val _bestStreakEver = MutableStateFlow(0)
    private val _loaded = MutableStateFlow(false)

    /** Deltas already in memory but not yet written to DataStore. Main thread only. */
    private var pending: List<StatsDelta> = emptyList()

    // Values DataStore is known to hold (after the load or the last successful write). Main thread only.
    private var savedFirst: Long? = null
    private var savedUnclean: Long? = null
    private var savedBest = 0

    /** Delayed coalescing write; null when none is waiting. Main thread only. */
    private var writeJob: Job? = null

    /** One edit at a time: after each edit memory = disk + [pending] exactly (no other batch is in flight). */
    private val writeLock = Mutex()

    /** Daily rows, ascending, at most [StatsMath.KEEP_DAYS] + [StatsMath.MAX_FUTURE_DAYS] rows. */
    val days: StateFlow<List<DailyStats>> = _days.asStateFlow()

    /** First day ShortsHunter ran (persisted once, never moved later); null until loaded. */
    val firstEpochDay: StateFlow<Long?> = _firstEpochDay.asStateFlow()

    /**
     * Latest day with a siren or emergency unlock; null if none yet. Persisted so it survives pruning, which keeps
     * [StatsMath.currentStreak] exact beyond [StatsMath.KEEP_DAYS]. Only moves later.
     */
    val lastUncleanEpochDay: StateFlow<Long?> = _lastUncleanEpochDay.asStateFlow()

    /** Longest streak observed so far: max of itself and the current streak on every [add] and on load. Persisted. */
    val bestStreakEver: StateFlow<Int> = _bestStreakEver.asStateFlow()

    /** True once the stored values have been read (or the read failed and memory started empty). */
    val loaded: StateFlow<Boolean> = _loaded.asStateFlow()

    init {
        scope.launch {
            val prefs = try {
                store.data.first()
            } catch (e: IOException) {
                emptyPreferences()
            }
            val today = epochDayOf(System.currentTimeMillis())
            savedFirst = prefs[KEY_FIRST_DAY]
            savedUnclean = prefs[KEY_LAST_UNCLEAN]
            savedBest = prefs[KEY_BEST_STREAK] ?: 0
            // First load without a stored first day = first run (this precedes or coincides with the first add).
            // A stored first day after today (clock was ahead) moves back to today; it never moves later.
            _firstEpochDay.value = minOf(savedFirst ?: today, today)
            // Merge with deltas added before the load finished. None of them is persisted yet: writes wait for load.
            update(StatsMath.decode(prefs[KEY_DAYS]), savedUnclean, savedBest, pending, today)
            _loaded.value = true
            if (needsWrite()) scheduleWrite()
        }
    }

    /** Main thread: applies [deltas] to memory now (synchronously); persistence is coalesced. */
    fun add(deltas: List<StatsDelta>) {
        if (deltas.isEmpty()) return
        update(
            _days.value, _lastUncleanEpochDay.value, _bestStreakEver.value, deltas,
            epochDayOf(System.currentTimeMillis()),
        )
        pending = pending + deltas
        scheduleWrite()
    }

    /** Row for the local date (system zone) of [nowMs], from memory; zero row if none. */
    fun today(nowMs: Long): DailyStats {
        val day = epochDayOf(nowMs)
        return _days.value.lastOrNull { it.epochDay == day } ?: DailyStats(day)
    }

    /** Persists pending changes now (service teardown); cancels the waiting coalesced write. */
    fun flush() {
        writeJob?.cancel()
        writeJob = null
        scope.launch { write() }
    }

    /** Sets memory to [baseDays] + [deltas] and updates the derived values (unclean day, best streak). */
    private fun update(
        baseDays: List<DailyStats>,
        baseUnclean: Long?,
        baseBest: Int,
        deltas: List<StatsDelta>,
        today: Long,
    ) {
        val prevUnclean = StatsMath.latestUnclean(baseUnclean, baseDays, today)
        val newDays = StatsMath.apply(baseDays, deltas, today)
        val newUnclean = StatsMath.latestUnclean(prevUnclean, newDays, today)
        _days.value = newDays
        _lastUncleanEpochDay.value = newUnclean
        val first = _firstEpochDay.value ?: return // before the load: streaks are computed once it finishes
        _bestStreakEver.value =
            StatsMath.bestStreakAfter(baseBest, baseDays, prevUnclean, newDays, newUnclean, today, first)
    }

    private fun needsWrite(): Boolean =
        pending.isNotEmpty() || savedFirst != _firstEpochDay.value ||
            savedUnclean != _lastUncleanEpochDay.value || savedBest != _bestStreakEver.value

    /** At most one write per [WRITE_DELAY_MS]: later adds join the waiting job. */
    private fun scheduleWrite() {
        if (writeJob != null) return
        writeJob = scope.launch {
            delay(WRITE_DELAY_MS)
            writeJob = null // adds from here on schedule the next write, at least WRITE_DELAY_MS later
            write()
        }
    }

    /** Merges memory into what DataStore holds (never a blind overwrite), then re-syncs memory from the result. */
    private suspend fun write() {
        _loaded.first { it }
        writeLock.withLock {
            if (!needsWrite()) return
            val first = _firstEpochDay.value ?: return
            val unclean = _lastUncleanEpochDay.value
            val best = _bestStreakEver.value
            val batch = pending
            pending = emptyList()
            try {
                val saved = store.edit { prefs ->
                    val today = epochDayOf(System.currentTimeMillis())
                    if (batch.isNotEmpty()) {
                        prefs[KEY_DAYS] =
                            StatsMath.encode(StatsMath.apply(StatsMath.decode(prefs[KEY_DAYS]), batch, today))
                    }
                    // First day: min-merge (it never moves later).
                    val storedFirst = prefs[KEY_FIRST_DAY]
                    if (storedFirst == null || first < storedFirst) prefs[KEY_FIRST_DAY] = first
                    // Unclean day: max-merge, except that a broken-clock value (> today + MAX_FUTURE_DAYS) is
                    // clamped to today, which lets this edit lower it.
                    val storedUnclean = prefs[KEY_LAST_UNCLEAN]
                    val mergedUnclean =
                        StatsMath.latestUnclean(listOfNotNull(storedUnclean, unclean).maxOrNull(), emptyList(), today)
                    if (mergedUnclean != null && mergedUnclean != storedUnclean) {
                        prefs[KEY_LAST_UNCLEAN] = mergedUnclean
                    }
                    // Best streak: max-merge.
                    if (best > (prefs[KEY_BEST_STREAK] ?: 0)) prefs[KEY_BEST_STREAK] = best
                }
                savedFirst = saved[KEY_FIRST_DAY]
                savedUnclean = saved[KEY_LAST_UNCLEAN]
                savedBest = saved[KEY_BEST_STREAK] ?: 0
                // Memory = disk + deltas added during the edit. A no-op normally; after a failed initial read it
                // brings the stored rows (and the stored first/unclean/best values, where further along) back.
                val today = epochDayOf(System.currentTimeMillis())
                _days.value = StatsMath.apply(StatsMath.decode(saved[KEY_DAYS]), pending, today)
                _firstEpochDay.value = listOfNotNull(_firstEpochDay.value, savedFirst).minOrNull()
                _lastUncleanEpochDay.value = StatsMath.latestUnclean(
                    listOfNotNull(_lastUncleanEpochDay.value, savedUnclean).maxOrNull(), _days.value, today,
                )
                _bestStreakEver.value = maxOf(_bestStreakEver.value, savedBest)
            } catch (e: IOException) {
                // Edit is transactional: nothing was written. Keep the batch for the next write; memory has it.
                pending = batch + pending
            }
        }
    }

    private fun epochDayOf(ms: Long): Long =
        Instant.ofEpochMilli(ms).atZone(ZoneId.systemDefault()).toLocalDate().toEpochDay()

    companion object {
        private const val WRITE_DELAY_MS = 2_000L
        private val KEY_DAYS = stringPreferencesKey("days")
        private val KEY_FIRST_DAY = longPreferencesKey("first_day")
        private val KEY_LAST_UNCLEAN = longPreferencesKey("last_unclean_day")
        private val KEY_BEST_STREAK = intPreferencesKey("best_streak")

        @Volatile private var instance: StatsRepository? = null

        /** Process-wide singleton bound to the application context. */
        fun get(context: Context): StatsRepository =
            instance ?: synchronized(this) {
                instance ?: StatsRepository(context.applicationContext).also { instance = it }
            }
    }
}
