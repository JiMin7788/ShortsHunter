package com.shortshunter.app.settings

import com.shortshunter.app.alert.AlertConfig

/**
 * User settings (pure tier). Field names are a contract consumed by M07/M08/M09.
 * Persisted by [SettingsRepository]; always read/written through [normalized].
 */
data class AppSettings(
    val vibrationCount: Int = 3,          // 1..10
    val warningDelaySec: Int = 3,         // 0..30
    val sirenVolume: Float = 1.0f,        // 0.1..1.0
    val unlockSteps: Int = 100,           // 10..1000
    val stopSirenOnExit: Boolean = false, // D1
    val sleepEnabled: Boolean = true,
    val sleepStartMinute: Int = 23 * 60,  // 0..1439, D2
    val sleepEndMinute: Int = 7 * 60,     // 0..1439
    val youtubeEnabled: Boolean = true,
    val instagramEnabled: Boolean = true,
    val onboardingDone: Boolean = false,
    val debugDump: Boolean = false,
) {
    /** Returns a copy with every numeric field coerced into its valid range. NaN volume falls back to the default. */
    fun normalized(): AppSettings = copy(
        vibrationCount = vibrationCount.coerceIn(VIBRATION_RANGE),
        warningDelaySec = warningDelaySec.coerceIn(DELAY_RANGE),
        sirenVolume = if (sirenVolume.isNaN()) DEFAULT_VOLUME else sirenVolume.coerceIn(VOLUME_RANGE),
        unlockSteps = unlockSteps.coerceIn(STEPS_RANGE),
        sleepStartMinute = sleepStartMinute.coerceIn(MINUTE_RANGE),
        sleepEndMinute = sleepEndMinute.coerceIn(MINUTE_RANGE),
    )

    /** Maps the normalized settings to the alert runtime config; unmapped [AlertConfig] fields keep their defaults. */
    fun toAlertConfig(): AlertConfig {
        val n = normalized()
        return AlertConfig(
            vibrationCount = n.vibrationCount,
            warningDelayMs = n.warningDelaySec * 1000L,
            sirenVolume = n.sirenVolume,
            unlockSteps = n.unlockSteps,
            stopSirenOnExit = n.stopSirenOnExit,
        )
    }

    /** Package names whose detection toggle is on. */
    fun enabledPackages(): Set<String> = buildSet {
        if (youtubeEnabled) add(PKG_YOUTUBE)
        if (instagramEnabled) add(PKG_INSTAGRAM)
    }

    companion object {
        const val PKG_YOUTUBE = "com.google.android.youtube"
        const val PKG_INSTAGRAM = "com.instagram.android"
        val VIBRATION_RANGE: IntRange = 1..10
        val DELAY_RANGE: IntRange = 0..30
        val STEPS_RANGE: IntRange = 10..1000
        val VOLUME_RANGE: ClosedFloatingPointRange<Float> = 0.1f..1.0f
        val MINUTE_RANGE: IntRange = 0..1439
        private const val DEFAULT_VOLUME = 1.0f
    }
}
