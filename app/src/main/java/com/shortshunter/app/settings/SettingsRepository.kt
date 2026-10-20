package com.shortshunter.app.settings

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.preferences.core.MutablePreferences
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

// A corrupt file is replaced with empty preferences (= defaults) instead of failing every read and write forever.
private val Context.settingsStore: DataStore<Preferences> by preferencesDataStore(
    name = "settings",
    corruptionHandler = ReplaceFileCorruptionHandler { emptyPreferences() },
)

/**
 * Persists [AppSettings] in DataStore Preferences (file `settings`), one key per field.
 * A corrupt file is reset to defaults.
 */
class SettingsRepository private constructor(context: Context) {

    private val store: DataStore<Preferences> = context.settingsStore

    /** Normalized settings; defaults for unset keys; a read [IOException] emits defaults. */
    val settings: Flow<AppSettings> = store.data
        .catch { e -> if (e is IOException) emit(emptyPreferences()) else throw e }
        .map { it.toAppSettings() }

    /** Atomically stores `transform(current).normalized()`. */
    suspend fun update(transform: (AppSettings) -> AppSettings) {
        store.edit { prefs -> prefs.putAppSettings(transform(prefs.toAppSettings()).normalized()) }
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

/** Normalized settings from stored preferences; unset keys (e.g. fields added after an older install) read defaults. */
internal fun Preferences.toAppSettings(): AppSettings {
    val d = AppSettings()
    return AppSettings(
        vibrationCount = this[SettingsKeys.VIBRATION_COUNT] ?: d.vibrationCount,
        warningDelaySec = this[SettingsKeys.WARNING_DELAY_SEC] ?: d.warningDelaySec,
        sirenVolume = this[SettingsKeys.SIREN_VOLUME] ?: d.sirenVolume,
        unlockSteps = this[SettingsKeys.UNLOCK_STEPS] ?: d.unlockSteps,
        stopSirenOnExit = this[SettingsKeys.STOP_SIREN_ON_EXIT] ?: d.stopSirenOnExit,
        sleepEnabled = this[SettingsKeys.SLEEP_ENABLED] ?: d.sleepEnabled,
        sleepStartMinute = this[SettingsKeys.SLEEP_START_MINUTE] ?: d.sleepStartMinute,
        sleepEndMinute = this[SettingsKeys.SLEEP_END_MINUTE] ?: d.sleepEndMinute,
        youtubeEnabled = this[SettingsKeys.YOUTUBE_ENABLED] ?: d.youtubeEnabled,
        instagramEnabled = this[SettingsKeys.INSTAGRAM_ENABLED] ?: d.instagramEnabled,
        onboardingDone = this[SettingsKeys.ONBOARDING_DONE] ?: d.onboardingDone,
        debugDump = this[SettingsKeys.DEBUG_DUMP] ?: d.debugDump,
        tiktokEnabled = this[SettingsKeys.TIKTOK_ENABLED] ?: d.tiktokEnabled,
        dailyAllowanceMin = this[SettingsKeys.DAILY_ALLOWANCE_MIN] ?: d.dailyAllowanceMin,
    ).normalized()
}

/** Writes every field of [s] (callers pass normalized settings), one key per field. */
internal fun MutablePreferences.putAppSettings(s: AppSettings) {
    this[SettingsKeys.VIBRATION_COUNT] = s.vibrationCount
    this[SettingsKeys.WARNING_DELAY_SEC] = s.warningDelaySec
    this[SettingsKeys.SIREN_VOLUME] = s.sirenVolume
    this[SettingsKeys.UNLOCK_STEPS] = s.unlockSteps
    this[SettingsKeys.STOP_SIREN_ON_EXIT] = s.stopSirenOnExit
    this[SettingsKeys.SLEEP_ENABLED] = s.sleepEnabled
    this[SettingsKeys.SLEEP_START_MINUTE] = s.sleepStartMinute
    this[SettingsKeys.SLEEP_END_MINUTE] = s.sleepEndMinute
    this[SettingsKeys.YOUTUBE_ENABLED] = s.youtubeEnabled
    this[SettingsKeys.INSTAGRAM_ENABLED] = s.instagramEnabled
    this[SettingsKeys.ONBOARDING_DONE] = s.onboardingDone
    this[SettingsKeys.DEBUG_DUMP] = s.debugDump
    this[SettingsKeys.TIKTOK_ENABLED] = s.tiktokEnabled
    this[SettingsKeys.DAILY_ALLOWANCE_MIN] = s.dailyAllowanceMin
}

/** DataStore key names (persisted format; never rename). */
internal object SettingsKeys {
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
    val TIKTOK_ENABLED = booleanPreferencesKey("tiktok_enabled")
    val DAILY_ALLOWANCE_MIN = intPreferencesKey("daily_allowance_min")
}
