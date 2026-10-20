package com.shortshunter.app.settings

import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.mutablePreferencesOf
import androidx.datastore.preferences.core.preferencesOf
import org.junit.Assert.assertEquals
import org.junit.Test

/** M14 §3: key mapping of [SettingsRepository] (pure Preferences objects, no DataStore file). */
class SettingsRepositoryTest {

    @Test
    fun freshInstallReadsDefaults() {
        assertEquals(AppSettings(), emptyPreferences().toAppSettings())
    }

    @Test
    fun oldInstallWithoutV2KeysReadsV2Defaults() {
        // Exactly the 12 keys an MVP install has written.
        val mvp = preferencesOf(
            intPreferencesKey("vibration_count") to 5,
            intPreferencesKey("warning_delay_sec") to 10,
            floatPreferencesKey("siren_volume") to 0.5f,
            intPreferencesKey("unlock_steps") to 200,
            booleanPreferencesKey("stop_siren_on_exit") to true,
            booleanPreferencesKey("sleep_enabled") to false,
            intPreferencesKey("sleep_start_minute") to 60,
            intPreferencesKey("sleep_end_minute") to 120,
            booleanPreferencesKey("youtube_enabled") to false,
            booleanPreferencesKey("instagram_enabled") to true,
            booleanPreferencesKey("onboarding_done") to true,
            booleanPreferencesKey("debug_dump") to true,
        )
        val expected = AppSettings(
            vibrationCount = 5, warningDelaySec = 10, sirenVolume = 0.5f, unlockSteps = 200, stopSirenOnExit = true,
            sleepEnabled = false, sleepStartMinute = 60, sleepEndMinute = 120, youtubeEnabled = false,
            instagramEnabled = true, onboardingDone = true, debugDump = true,
            tiktokEnabled = true, dailyAllowanceMin = 0,
        )
        assertEquals(expected, mvp.toAppSettings())
    }

    @Test
    fun v2KeysPersistedUnderSpecNames() {
        val prefs = mutablePreferencesOf()
        prefs.putAppSettings(AppSettings(tiktokEnabled = false, dailyAllowanceMin = 30))
        assertEquals(false, prefs[booleanPreferencesKey("tiktok_enabled")])
        assertEquals(30, prefs[intPreferencesKey("daily_allowance_min")])
        val names = prefs.asMap().keys.map { it.name }.toSet()
        assertEquals(
            setOf(
                "vibration_count", "warning_delay_sec", "siren_volume", "unlock_steps", "stop_siren_on_exit",
                "sleep_enabled", "sleep_start_minute", "sleep_end_minute", "youtube_enabled", "instagram_enabled",
                "onboarding_done", "debug_dump", "tiktok_enabled", "daily_allowance_min",
            ),
            names,
        )
    }

    @Test
    fun roundTripKeepsEveryField() {
        val s = AppSettings(
            vibrationCount = 0, warningDelaySec = 0, sirenVolume = 0.3f, unlockSteps = 1000, stopSirenOnExit = true,
            sleepEnabled = false, sleepStartMinute = 1, sleepEndMinute = 1439, youtubeEnabled = false,
            instagramEnabled = false, onboardingDone = true, debugDump = true, tiktokEnabled = false,
            dailyAllowanceMin = 120,
        )
        val prefs = mutablePreferencesOf()
        prefs.putAppSettings(s)
        assertEquals(s, prefs.toAppSettings())
    }

    @Test
    fun storedOutOfRangeValuesAreNormalizedOnRead() {
        val prefs = preferencesOf(
            intPreferencesKey("daily_allowance_min") to 500,
            intPreferencesKey("vibration_count") to -3,
        )
        val s = prefs.toAppSettings()
        assertEquals(120, s.dailyAllowanceMin)
        assertEquals(0, s.vibrationCount)
    }
}
