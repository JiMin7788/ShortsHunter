package com.shortshunter.app.settings

import android.content.Context
import com.shortshunter.app.alert.EmergencyLogPort
import androidx.datastore.core.DataStore
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.IOException
import java.time.ZoneId

// A corrupt file is replaced with an empty log instead of failing every read and write forever.
private val Context.emergencyLogStore: DataStore<Preferences> by preferencesDataStore(
    name = "emergency_log",
    corruptionHandler = ReplaceFileCorruptionHandler { emptyPreferences() },
)

/**
 * Emergency-unlock log persisted in DataStore file `emergency_log` (single string key).
 * Reads are served synchronously from memory; writes update memory first, then persist asynchronously.
 * Fail-closed (F1): until the initial read has finished ([loaded]), [usedToday] reports the limit as used up.
 * A corrupt file is reset to an empty log. Main-thread use only (see architecture §2).
 */
class EmergencyLogRepository private constructor(context: Context) : EmergencyLogPort {

    private val store: DataStore<Preferences> = context.emergencyLogStore
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val _entries = MutableStateFlow<List<Long>>(emptyList())
    private val _loaded = MutableStateFlow(false)

    /** Emergency-unlock timestamps (epoch ms, ascending, pruned to 30 days). UI counts must come from here. */
    val entries: StateFlow<List<Long>> = _entries.asStateFlow()

    /** True once the initial DataStore read has finished (also when that read failed); never goes back to false. */
    val loaded: StateFlow<Boolean> = _loaded.asStateFlow()

    init {
        scope.launch {
            val stored = try {
                store.data
                    .catch { e -> if (e is IOException) emit(emptyPreferences()) else throw e }
                    .first()[KEY_ENTRIES]
            } catch (e: IOException) {
                null
            }
            // Merge with anything recorded before the load finished.
            _entries.update { current ->
                EmergencyLog.merge(EmergencyLog.decode(stored), current, System.currentTimeMillis())
            }
            // After the merge, so the first unlocked count already includes the stored history.
            _loaded.value = true
        }
    }

    /**
     * Count of unlocks on the current local date (system zone), from memory.
     *
     * Fail-closed: returns [Int.MAX_VALUE] while [loaded] is false, so no emergency unlock can be granted on
     * unknown history. For enforcement only — UI must display counts from [entries], never from this value.
     */
    override fun usedToday(nowMs: Long): Int =
        EmergencyLog.usedTodayOrLocked(_entries.value, _loaded.value, nowMs, ZoneId.systemDefault())

    /**
     * Adds [atMs] to memory immediately and persists the pruned list asynchronously. After a successful write,
     * memory is re-synced with what is on disk, so history missed by a failed initial read is restored.
     */
    override fun record(atMs: Long) {
        _entries.update { EmergencyLog.prune(it + atMs, atMs) }
        scope.launch {
            try {
                val written = store.edit { prefs ->
                    val merged = EmergencyLog.merge(EmergencyLog.decode(prefs[KEY_ENTRIES]), listOf(atMs), atMs)
                    prefs[KEY_ENTRIES] = EmergencyLog.encode(merged)
                }
                val onDisk = EmergencyLog.decode(written[KEY_ENTRIES])
                _entries.update { current -> EmergencyLog.merge(onDisk, current, atMs) }
            } catch (e: IOException) {
                // Persist failed; in-memory value still counts for this process.
            }
        }
    }

    companion object {
        private val KEY_ENTRIES = stringPreferencesKey("entries")

        @Volatile private var instance: EmergencyLogRepository? = null

        /** Process-wide singleton bound to the application context. */
        fun get(context: Context): EmergencyLogRepository =
            instance ?: synchronized(this) {
                instance ?: EmergencyLogRepository(context.applicationContext).also { instance = it }
            }
    }
}
