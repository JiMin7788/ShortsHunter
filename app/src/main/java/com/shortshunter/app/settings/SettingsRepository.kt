package com.shortshunter.app.settings

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import java.io.IOException

private val Context.settingsStore: DataStore<Preferences> by preferencesDataStore(name = "settings")

/** Persists [AppSettings] in DataStore Preferences (file `settings`), one key per field. */
class SettingsRepository private constructor(context: Context) {

    private val store: DataStore<Preferences> = context.settingsStore

    /** Normalized settings; defaults for unset keys; a read [IOException] emits defaults. */
    val settings: Flow<AppSettings> = store.data
        .catch { e -> if (e is IOException) emit(emptyPreferences()) else throw e }
        .map { it.toSettings() }

    /** Atomically stores `transform(current).normalized()`. */
    suspend fun update(transform: (AppSettings) -> AppSettings) {
        store.edit { prefs ->
            val next = transform(prefs.toSettings()).normalized()
            prefs[Keys.VIBRATION_COUNT] = next.vibrationCount
            prefs[Keys.WARNING_DELAY_SEC] = next.warningDelaySec
            prefs[Keys.SIREN_VOLUME] = next.sirenVolume
            prefs[Keys.UNLOCK_STEPS] = next.unlockSteps
            prefs[Keys.STOP_SIREN_ON_EXIT] = next.stopSirenOnExit
            prefs[Keys.SLEEP_ENABLED] = next.sleepEnabled
            prefs[Keys.SLEEP_START_MINUTE] = next.sleepStartMinute
            prefs[Keys.SLEEP_END_MINUTE] = next.sleepEndMinute
            prefs[Keys.YOUTUBE_ENABLED] = next.youtubeEnabled
            prefs[Keys.INSTAGRAM_ENABLED] = next.instagramEnabled
            prefs[Keys.ONBOARDING_DONE] = next.onboardingDone
            prefs[Keys.DEBUG_DUMP] = next.debugDump
        }
    }

    private fun Preferences.toSettings(): AppSettings {
        val d = AppSettings()
        return AppSettings(
            vibrationCount = this[Keys.VIBRATION_COUNT] ?: d.vibrationCount,
            warningDelaySec = this[Keys.WARNING_DELAY_SEC] ?: d.warningDelaySec,
            sirenVolume = this[Keys.SIREN_VOLUME] ?: d.sirenVolume,
            unlockSteps = this[Keys.UNLOCK_STEPS] ?: d.unlockSteps,
            stopSirenOnExit = this[Keys.STOP_SIREN_ON_EXIT] ?: d.stopSirenOnExit,
            sleepEnabled = this[Keys.SLEEP_ENABLED] ?: d.sleepEnabled,
            sleepStartMinute = this[Keys.SLEEP_START_MINUTE] ?: d.sleepStartMinute,
            sleepEndMinute = this[Keys.SLEEP_END_MINUTE] ?: d.sleepEndMinute,
            youtubeEnabled = this[Keys.YOUTUBE_ENABLED] ?: d.youtubeEnabled,
            instagramEnabled = this[Keys.INSTAGRAM_ENABLED] ?: d.instagramEnabled,
            onboardingDone = this[Keys.ONBOARDING_DONE] ?: d.onboardingDone,
            debugDump = this[Keys.DEBUG_DUMP] ?: d.debugDump,
        ).normalized()
    }

    private object Keys {
        val VIBRATION_COUNT = intPreferencesKey("vibration_count")
        val WARNING_DELAY_SEC = intPreferencesKey("warning_delay_sec")
        val SIREN_VOLUME = floatPreferencesKey("siren_volume")
        val UNLOCK_STEPS = intPreferencesKey("unlock_steps")
        val STOP_SIREN_ON_EXIT = booleanPreferencesKey("stop_siren_on_exit")
        val SLEEP_ENABLED = booleanPreferencesKey("sleep_enabled")
        val SLEEP_START_MINUTE = intPreferencesKey("sleep_start_minute")
        val SLEEP_END_MINUTE = intPreferencesKey("sleep_end_minute")
        val YOUTUBE_ENABLED = booleanPreferencesKey("youtube_enabled")
        val INSTAGRAM_ENABLED = booleanPreferencesKey("instagram_enabled")
        val ONBOARDING_DONE = booleanPreferencesKey("onboarding_done")
        val DEBUG_DUMP = booleanPreferencesKey("debug_dump")
    }

    companion object {
        @Volatile private var instance: SettingsRepository? = null

        /** Process-wide singleton bound to the application context. */
        fun get(context: Context): SettingsRepository =
            instance ?: synchronized(this) {
                instance ?: SettingsRepository(context.applicationContext).also { instance = it }
            }
    }
}
