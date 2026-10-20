package com.shortshunter.app.settings

import com.shortshunter.app.alert.AlertConfig
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AppSettingsTest {

    @Test
    fun defaultsMatchSpec() {
        val s = AppSettings()
        assertEquals(3, s.vibrationCount)
        assertEquals(3, s.warningDelaySec)
        assertEquals(1.0f, s.sirenVolume, 0f)
        assertEquals(100, s.unlockSteps)
        assertFalse(s.stopSirenOnExit)
        assertTrue(s.sleepEnabled)
        assertEquals(1380, s.sleepStartMinute)
        assertEquals(420, s.sleepEndMinute)
        assertTrue(s.youtubeEnabled)
        assertTrue(s.instagramEnabled)
        assertFalse(s.onboardingDone)
        assertFalse(s.debugDump)
        assertEquals(s, s.normalized())
    }

    @Test
    fun normalizedClampsBelowRange() {
        val n = AppSettings(
            vibrationCount = 0, warningDelaySec = -5, sirenVolume = 0f, unlockSteps = 1,
            sleepStartMinute = -1, sleepEndMinute = -100,
        ).normalized()
        assertEquals(1, n.vibrationCount)
        assertEquals(0, n.warningDelaySec)
        assertEquals(0.1f, n.sirenVolume, 0f)
        assertEquals(10, n.unlockSteps)
        assertEquals(0, n.sleepStartMinute)
        assertEquals(0, n.sleepEndMinute)
    }

    @Test
    fun normalizedClampsAboveRange() {
        val n = AppSettings(
            vibrationCount = 11, warningDelaySec = 31, sirenVolume = 2f, unlockSteps = 5000,
            sleepStartMinute = 1440, sleepEndMinute = 9999,
        ).normalized()
        assertEquals(10, n.vibrationCount)
        assertEquals(30, n.warningDelaySec)
        assertEquals(1.0f, n.sirenVolume, 0f)
        assertEquals(1000, n.unlockSteps)
        assertEquals(1439, n.sleepStartMinute)
        assertEquals(1439, n.sleepEndMinute)
    }

    @Test
    fun normalizedKeepsInRangeAndNonNumericFields() {
        val s = AppSettings(
            vibrationCount = 7, warningDelaySec = 0, sirenVolume = 0.5f, unlockSteps = 10,
            stopSirenOnExit = true, sleepEnabled = false, sleepStartMinute = 0, sleepEndMinute = 1439,
            youtubeEnabled = false, instagramEnabled = false, onboardingDone = true, debugDump = true,
        )
        assertEquals(s, s.normalized())
    }

    @Test
    fun normalizedNaNVolumeFallsBackToDefault() {
        assertEquals(1.0f, AppSettings(sirenVolume = Float.NaN).normalized().sirenVolume, 0f)
    }

    @Test
    fun toAlertConfigMapsFields() {
        val c = AppSettings(
            vibrationCount = 5, warningDelaySec = 12, sirenVolume = 0.4f, unlockSteps = 250, stopSirenOnExit = true,
        ).toAlertConfig()
        val d = AlertConfig()
        assertEquals(5, c.vibrationCount)
        assertEquals(12_000L, c.warningDelayMs)
        assertEquals(0.4f, c.sirenVolume, 0f)
        assertEquals(250, c.unlockSteps)
        assertTrue(c.stopSirenOnExit)
        assertEquals(d.emergencyDailyLimit, c.emergencyDailyLimit)
        assertEquals(d.strictWindowMs, c.strictWindowMs)
    }

    @Test
    fun toAlertConfigUsesNormalizedValues() {
        val c = AppSettings(vibrationCount = 99, warningDelaySec = 100, sirenVolume = 5f, unlockSteps = 0).toAlertConfig()
        assertEquals(10, c.vibrationCount)
        assertEquals(30_000L, c.warningDelayMs)
        assertEquals(1.0f, c.sirenVolume, 0f)
        assertEquals(10, c.unlockSteps)
    }

    @Test
    fun defaultsToAlertConfigEqualsAlertConfigDefaults() {
        assertEquals(AlertConfig(), AppSettings().toAlertConfig())
    }

    @Test
    fun enabledPackagesAllCombinations() {
        val yt = AppSettings.PKG_YOUTUBE
        val ig = AppSettings.PKG_INSTAGRAM
        assertEquals(setOf(yt, ig), AppSettings(youtubeEnabled = true, instagramEnabled = true).enabledPackages())
        assertEquals(setOf(yt), AppSettings(youtubeEnabled = true, instagramEnabled = false).enabledPackages())
        assertEquals(setOf(ig), AppSettings(youtubeEnabled = false, instagramEnabled = true).enabledPackages())
        assertEquals(emptySet<String>(), AppSettings(youtubeEnabled = false, instagramEnabled = false).enabledPackages())
    }

    @Test
    fun packageConstants() {
        assertEquals("com.google.android.youtube", AppSettings.PKG_YOUTUBE)
        assertEquals("com.instagram.android", AppSettings.PKG_INSTAGRAM)
    }
}
