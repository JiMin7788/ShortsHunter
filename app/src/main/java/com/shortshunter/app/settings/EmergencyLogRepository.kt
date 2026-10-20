package com.shortshunter.app.settings

import android.content.Context
import com.shortshunter.app.alert.EmergencyLogPort
import androidx.datastore.core.DataStore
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

private val Context.emergencyLogStore: DataStore<Preferences> by preferencesDataStore(name = "emergency_log")

/**
 * Emergency-unlock log persisted in DataStore file `emergency_log` (single string key).
 * Reads are served synchronously from memory; writes update memory first, then persist asynchronously.
 * Main-thread use only (see architecture §2).
 */
class EmergencyLogRepository private constructor(context: Context) : EmergencyLogPort {

    private val store: DataStore<Preferences> = context.emergencyLogStore
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val _entries = MutableStateFlow<List<Long>>(emptyList())

    /** Emergency-unlock timestamps (epoch ms, ascending, pruned to 30 days) for UI. */
    val entries: StateFlow<List<Long>> = _entries.asStateFlow()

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
                EmergencyLog.prune((EmergencyLog.decode(stored) + current).distinct(), System.currentTimeMillis())
            }
        }
    }

    /** Count of unlocks on the current local date (system zone), from memory. */
    override fun usedToday(nowMs: Long): Int =
        EmergencyLog.countOnDay(_entries.value, nowMs, ZoneId.systemDefault())

    /** Adds [atMs] to memory immediately and persists the pruned list asynchronously. */
    override fun record(atMs: Long) {
        _entries.update { EmergencyLog.prune(it + atMs, atMs) }
        scope.launch {
            try {
                store.edit { prefs ->
                    val merged = (EmergencyLog.decode(prefs[KEY_ENTRIES]) + atMs).distinct()
                    prefs[KEY_ENTRIES] = EmergencyLog.encode(EmergencyLog.prune(merged, atMs))
                }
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
