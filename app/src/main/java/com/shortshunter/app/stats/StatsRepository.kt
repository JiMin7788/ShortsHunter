package com.shortshunter.app.stats

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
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
import java.io.IOException
import java.time.Instant
import java.time.ZoneId

private val Context.statsStore: DataStore<Preferences> by preferencesDataStore(name = "stats")

/**
 * Daily stats (D10) persisted in DataStore file `stats`: one string key ([StatsMath.encode]) and one long key
 * (first day). Nothing else is stored. Reads are served from memory; [add] updates memory synchronously and
 * persistence is coalesced to at most one DataStore write per [WRITE_DELAY_MS]; [flush] writes now.
 * Main-thread use only (architecture §2).
 */
class StatsRepository private constructor(context: Context) {

    private val store: DataStore<Preferences> = context.statsStore
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val _days = MutableStateFlow<List<DailyStats>>(emptyList())
    private val _firstEpochDay = MutableStateFlow<Long?>(null)
    private val _loaded = MutableStateFlow(false)

    /** Deltas already in memory but not yet written to DataStore. Main thread only. */
    private var pending: List<StatsDelta> = emptyList()

    /** True once DataStore is known to hold the first-day key. Main thread only. */
    private var firstDaySaved = false

    /** Delayed coalescing write; null when none is waiting. Main thread only. */
    private var writeJob: Job? = null

    /** Daily rows, ascending, at most [StatsMath.KEEP_DAYS] rows. */
    val days: StateFlow<List<DailyStats>> = _days.asStateFlow()

    /** First day ShortsHunter ran (persisted once, never moved later); null until loaded. */
    val firstEpochDay: StateFlow<Long?> = _firstEpochDay.asStateFlow()

    /** True once the stored rows have been read (or the read failed and memory started empty). */
    val loaded: StateFlow<Boolean> = _loaded.asStateFlow()

    init {
        scope.launch {
            val prefs = try {
                store.data.first()
            } catch (e: IOException) {
                emptyPreferences()
            }
            val today = epochDayOf(System.currentTimeMillis())
            // Merge with deltas added before the load finished. None of them is persisted yet: writes wait for load.
            _days.value = StatsMath.apply(StatsMath.decode(prefs[KEY_DAYS]), pending, today)
            val storedFirst = prefs[KEY_FIRST_DAY]
            firstDaySaved = storedFirst != null
            // First load without a stored first day = first run (this precedes or coincides with the first add).
            _firstEpochDay.value = storedFirst ?: today
            _loaded.value = true
            if (pending.isNotEmpty() || !firstDaySaved) scheduleWrite()
        }
    }

    /** Main thread: applies [deltas] to memory now (synchronously); persistence is coalesced. */
    fun add(deltas: List<StatsDelta>) {
        if (deltas.isEmpty()) return
        _days.value = StatsMath.apply(_days.value, deltas, epochDayOf(System.currentTimeMillis()))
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

    /** At most one write per [WRITE_DELAY_MS]: later adds join the waiting job. */
    private fun scheduleWrite() {
        if (writeJob != null) return
        writeJob = scope.launch {
            delay(WRITE_DELAY_MS)
            writeJob = null // adds from here on schedule the next write, at least WRITE_DELAY_MS later
            write()
        }
    }

    /** Merges the pending deltas into what DataStore holds (never a blind overwrite). */
    private suspend fun write() {
        _loaded.first { it }
        val first = _firstEpochDay.value ?: return
        if (pending.isEmpty() && firstDaySaved) return
        val batch = pending
        pending = emptyList()
        try {
            val saved = store.edit { prefs ->
                if (batch.isNotEmpty()) {
                    val today = epochDayOf(System.currentTimeMillis())
                    prefs[KEY_DAYS] = StatsMath.encode(StatsMath.apply(StatsMath.decode(prefs[KEY_DAYS]), batch, today))
                }
                if (prefs[KEY_FIRST_DAY] == null) prefs[KEY_FIRST_DAY] = first
            }
            firstDaySaved = true
            // Only differs after a failed initial read: the stored (earlier) first day wins, it never moves later.
            saved[KEY_FIRST_DAY]?.let { if (it < first) _firstEpochDay.value = it }
        } catch (e: IOException) {
            // Edit is transactional: nothing was written. Keep the batch for the next write; memory already has it.
            pending = batch + pending
        }
    }

    private fun epochDayOf(ms: Long): Long =
        Instant.ofEpochMilli(ms).atZone(ZoneId.systemDefault()).toLocalDate().toEpochDay()

    companion object {
        private const val WRITE_DELAY_MS = 2_000L
        private val KEY_DAYS = stringPreferencesKey("days")
        private val KEY_FIRST_DAY = longPreferencesKey("first_day")

        @Volatile private var instance: StatsRepository? = null

        /** Process-wide singleton bound to the application context. */
        fun get(context: Context): StatsRepository =
            instance ?: synchronized(this) {
                instance ?: StatsRepository(context.applicationContext).also { instance = it }
            }
    }
}
