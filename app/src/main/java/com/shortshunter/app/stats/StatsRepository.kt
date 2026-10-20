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
            val stored = prefs.toValues()
            savedFirst = stored.firstEpochDay
            savedUnclean = stored.lastUncleanEpochDay
            savedBest = stored.bestStreakEver
            // Merge with deltas added before the load finished. None of them is persisted yet: writes wait for load.
            setMemory(StatsMerge.onLoad(stored, pending, epochDayOf(System.currentTimeMillis())))
            _loaded.value = true
            if (needsWrite()) scheduleWrite()
        }
    }

    /** Main thread: applies [deltas] to memory now (synchronously); persistence is coalesced. */
    fun add(deltas: List<StatsDelta>) {
        if (deltas.isEmpty()) return
        setMemory(StatsMerge.applyDeltas(memory(), deltas, epochDayOf(System.currentTimeMillis())))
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

    private fun memory() =
        StatsValues(_days.value, _firstEpochDay.value, _lastUncleanEpochDay.value, _bestStreakEver.value)

    private fun setMemory(v: StatsValues) {
        _days.value = v.days
        _firstEpochDay.value = v.firstEpochDay
        _lastUncleanEpochDay.value = v.lastUncleanEpochDay
        _bestStreakEver.value = v.bestStreakEver
    }

    private fun Preferences.toValues() = StatsValues(
        days = StatsMath.decode(this[KEY_DAYS]),
        firstEpochDay = this[KEY_FIRST_DAY],
        lastUncleanEpochDay = this[KEY_LAST_UNCLEAN],
        bestStreakEver = this[KEY_BEST_STREAK] ?: 0,
    )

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
            val mem = memory()
            if (mem.firstEpochDay == null) return
            val batch = pending
            pending = emptyList()
            try {
                // Merge memory into what DataStore holds (StatsMerge.toDisk); write only the keys that change.
                val saved = store.edit { prefs ->
                    val disk = prefs.toValues()
                    val merged = StatsMerge.toDisk(disk, mem, batch, epochDayOf(System.currentTimeMillis()))
                    if (batch.isNotEmpty()) prefs[KEY_DAYS] = StatsMath.encode(merged.days)
                    merged.firstEpochDay?.let { if (it != disk.firstEpochDay) prefs[KEY_FIRST_DAY] = it }
                    merged.lastUncleanEpochDay?.let {
                        if (it != disk.lastUncleanEpochDay) prefs[KEY_LAST_UNCLEAN] = it
                    }
                    if (merged.bestStreakEver > disk.bestStreakEver) prefs[KEY_BEST_STREAK] = merged.bestStreakEver
                }.toValues()
                savedFirst = saved.firstEpochDay
                savedUnclean = saved.lastUncleanEpochDay
                savedBest = saved.bestStreakEver
                // Memory = disk + deltas added during the edit (StatsMerge.afterWrite).
                setMemory(StatsMerge.afterWrite(memory(), saved, pending, epochDayOf(System.currentTimeMillis())))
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

/** The four persisted stats values (D10: plain numbers only), also [StatsRepository]'s in-memory view. */
internal data class StatsValues(
    /** Daily rows, ascending. */
    val days: List<DailyStats>,
    /** First day ShortsHunter ran; null until known. */
    val firstEpochDay: Long?,
    /** Latest day with a siren or emergency unlock; null if none. */
    val lastUncleanEpochDay: Long?,
    /** Longest streak observed so far. */
    val bestStreakEver: Int,
)

/**
 * The merge steps of [StatsRepository] as pure functions (FIX1 A13: unit-tested; the repository only adds DataStore
 * I/O and write coalescing around them). `today` is the local epoch day of "now".
 */
internal object StatsMerge {

    /**
     * Memory after [deltas] were added to [base]: rows merged ([StatsMath.apply]), the latest unclean day moved
     * forward and, once [StatsValues.firstEpochDay] is known, the best streak raised ([StatsMath.bestStreakAfter]).
     * Before the load (first day unknown) the best streak is left alone: [onLoad] computes it.
     */
    fun applyDeltas(base: StatsValues, deltas: List<StatsDelta>, today: Long): StatsValues {
        val prevUnclean = StatsMath.latestUnclean(base.lastUncleanEpochDay, base.days, today)
        val newDays = StatsMath.apply(base.days, deltas, today)
        val newUnclean = StatsMath.latestUnclean(prevUnclean, newDays, today)
        val first = base.firstEpochDay
        val best = if (first == null) {
            base.bestStreakEver
        } else {
            StatsMath.bestStreakAfter(base.bestStreakEver, base.days, prevUnclean, newDays, newUnclean, today, first)
        }
        return StatsValues(newDays, first, newUnclean, best)
    }

    /**
     * Memory once the initial read returned [stored]: the stored values plus the [pending] deltas added before the
     * load finished (memory from before the load is replaced; those deltas are all in [pending]). No stored first
     * day = first run -> today; a stored first day after today (clock was ahead) moves back to today, never later.
     */
    fun onLoad(stored: StatsValues, pending: List<StatsDelta>, today: Long): StatsValues =
        applyDeltas(stored.copy(firstEpochDay = minOf(stored.firstEpochDay ?: today, today)), pending, today)

    /**
     * What one write stores: [disk] (current DataStore content) merged with [memory] and the not-yet-written
     * [batch], never a blind overwrite. Rows = disk rows + [batch] (disk rows untouched when [batch] is empty);
     * first day min-merged (never moves later); latest unclean day max-merged, except that a broken-clock value
     * (> today + [StatsMath.MAX_FUTURE_DAYS]) is clamped to today, which lets a write lower it; best streak
     * max-merged.
     */
    fun toDisk(disk: StatsValues, memory: StatsValues, batch: List<StatsDelta>, today: Long): StatsValues =
        StatsValues(
            days = if (batch.isEmpty()) disk.days else StatsMath.apply(disk.days, batch, today),
            firstEpochDay = listOfNotNull(disk.firstEpochDay, memory.firstEpochDay).minOrNull(),
            lastUncleanEpochDay = StatsMath.latestUnclean(
                listOfNotNull(disk.lastUncleanEpochDay, memory.lastUncleanEpochDay).maxOrNull(), emptyList(), today,
            ),
            bestStreakEver = maxOf(disk.bestStreakEver, memory.bestStreakEver),
        )

    /**
     * Memory after a successful write: what DataStore now holds ([saved]) plus the [pending] deltas added during the
     * edit; first day min-merged, unclean day max-merged, best streak max-merged with [memory]. A no-op normally;
     * after a failed initial read it brings the stored rows (and stored values that are further along) back.
     */
    fun afterWrite(memory: StatsValues, saved: StatsValues, pending: List<StatsDelta>, today: Long): StatsValues {
        val days = StatsMath.apply(saved.days, pending, today)
        return StatsValues(
            days = days,
            firstEpochDay = listOfNotNull(memory.firstEpochDay, saved.firstEpochDay).minOrNull(),
            lastUncleanEpochDay = StatsMath.latestUnclean(
                listOfNotNull(memory.lastUncleanEpochDay, saved.lastUncleanEpochDay).maxOrNull(), days, today,
            ),
            bestStreakEver = maxOf(memory.bestStreakEver, saved.bestStreakEver),
        )
    }
}
