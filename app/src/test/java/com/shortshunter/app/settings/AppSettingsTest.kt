package com.shortshunter.app.settings

import com.shortshunter.app.alert.AlertConfig
import com.shortshunter.app.detect.TargetApps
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
        assertTrue(s.tiktokEnabled)
        assertEquals(0, s.dailyAllowanceMin)
        assertEquals(s, s.normalized())
    }

    @Test
    fun normalizedClampsBelowRange() {
        // M14 (F6): vibration 0 is now valid, so the below-range probe moved from 0 to -1.
        val n = AppSettings(
            vibrationCount = -1, warningDelaySec = -5, sirenVolume = 0f, unlockSteps = 1,
            sleepStartMinute = -1, sleepEndMinute = -100, dailyAllowanceMin = -5,
        ).normalized()
        assertEquals(0, n.vibrationCount)
        assertEquals(0, n.warningDelaySec)
        assertEquals(0.1f, n.sirenVolume, 0f)
        assertEquals(10, n.unlockSteps)
        assertEquals(0, n.sleepStartMinute)
        assertEquals(0, n.sleepEndMinute)
        assertEquals(0, n.dailyAllowanceMin)
    }

    @Test
    fun normalizedClampsAboveRange() {
        val n = AppSettings(
            vibrationCount = 11, warningDelaySec = 31, sirenVolume = 2f, unlockSteps = 5000,
            sleepStartMinute = 1440, sleepEndMinute = 9999, dailyAllowanceMin = 121,
        ).normalized()
        assertEquals(10, n.vibrationCount)
        assertEquals(30, n.warningDelaySec)
        assertEquals(1.0f, n.sirenVolume, 0f)
        assertEquals(1000, n.unlockSteps)
        assertEquals(1439, n.sleepStartMinute)
        assertEquals(1439, n.sleepEndMinute)
        assertEquals(120, n.dailyAllowanceMin)
    }

    @Test
    fun normalizedKeepsInRangeAndNonNumericFields() {
        val s = AppSettings(
            vibrationCount = 7, warningDelaySec = 0, sirenVolume = 0.5f, unlockSteps = 10,
            stopSirenOnExit = true, sleepEnabled = false, sleepStartMinute = 0, sleepEndMinute = 1439,
            youtubeEnabled = false, instagramEnabled = false, onboardingDone = true, debugDump = true,
            tiktokEnabled = false, dailyAllowanceMin = 120,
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
            dailyAllowanceMin = 45,
        ).toAlertConfig()
        val d = AlertConfig()
        assertEquals(5, c.vibrationCount)
        assertEquals(12_000L, c.warningDelayMs)
        assertEquals(0.4f, c.sirenVolume, 0f)
        assertEquals(250, c.unlockSteps)
        assertTrue(c.stopSirenOnExit)
        assertEquals(45 * 60_000L, c.dailyAllowanceMs)
        assertEquals(d.emergencyDailyLimit, c.emergencyDailyLimit)
        assertEquals(d.strictWindowMs, c.strictWindowMs)
    }

    @Test
    fun toAlertConfigUsesNormalizedValues() {
        val c = AppSettings(
            vibrationCount = 99, warningDelaySec = 100, sirenVolume = 5f, unlockSteps = 0, dailyAllowanceMin = 999,
        ).toAlertConfig()
        assertEquals(10, c.vibrationCount)
        assertEquals(30_000L, c.warningDelayMs)
        assertEquals(1.0f, c.sirenVolume, 0f)
        assertEquals(10, c.unlockSteps)
        assertEquals(120 * 60_000L, c.dailyAllowanceMs)
        assertEquals(0L, AppSettings(dailyAllowanceMin = -1).toAlertConfig().dailyAllowanceMs)
    }

    @Test
    fun defaultsToAlertConfigEqualsAlertConfigDefaults() {
        assertEquals(AlertConfig(), AppSettings().toAlertConfig())
    }

    @Test
    fun enabledPackagesAllCombinations() {
        // M14 (D9): TikTok defaults on, so the YouTube/Instagram combinations pin it off explicitly.
        val yt = AppSettings.PKG_YOUTUBE
        val ig = AppSettings.PKG_INSTAGRAM
        fun pkgs(y: Boolean, i: Boolean) =
            AppSettings(youtubeEnabled = y, instagramEnabled = i, tiktokEnabled = false).enabledPackages()
        assertEquals(setOf(yt, ig), pkgs(y = true, i = true))
        assertEquals(setOf(yt), pkgs(y = true, i = false))
        assertEquals(setOf(ig), pkgs(y = false, i = true))
        assertEquals(emptySet<String>(), pkgs(y = false, i = false))
    }

    @Test
    fun packageConstants() {
        assertEquals("com.google.android.youtube", AppSettings.PKG_YOUTUBE)
        assertEquals("com.instagram.android", AppSettings.PKG_INSTAGRAM)
    }

    // ==== M14 AC10 ====

    @Test
    fun m14ac10_rangesV2() {
        assertEquals(0..10, AppSettings.VIBRATION_RANGE)
        assertEquals(0..120, AppSettings.ALLOWANCE_RANGE)
    }

    @Test
    fun m14ac10_vibrationZeroAllowedAndMapped() {
        val s = AppSettings(vibrationCount = 0)
        assertEquals(s, s.normalized())
        assertEquals(0, s.toAlertConfig().vibrationCount)
    }

    @Test
    fun m14ac10_allowanceInRangeKeptAndMappedToMs() {
        for (min in listOf(0, 5, 60, 115, 120)) {
            val s = AppSettings(dailyAllowanceMin = min)
            assertEquals(min, s.normalized().dailyAllowanceMin)
            assertEquals(min * 60_000L, s.toAlertConfig().dailyAllowanceMs)
        }
    }

    @Test
    fun m14ac10_enabledPackagesTikTokOnOff() {
        val yt = AppSettings.PKG_YOUTUBE
        val ig = AppSettings.PKG_INSTAGRAM
        assertEquals(setOf(yt, ig) + TargetApps.TIKTOK, AppSettings().enabledPackages())
        assertEquals(setOf(yt, ig), AppSettings(tiktokEnabled = false).enabledPackages())
        assertEquals(
            TargetApps.TIKTOK,
            AppSettings(youtubeEnabled = false, instagramEnabled = false, tiktokEnabled = true).enabledPackages(),
        )
    }

    @Test
    fun m14ac10_packageConstantsAliasTargetApps() {
        assertEquals(TargetApps.YOUTUBE, AppSettings.PKG_YOUTUBE)
        assertEquals(TargetApps.INSTAGRAM, AppSettings.PKG_INSTAGRAM)
    }
}
