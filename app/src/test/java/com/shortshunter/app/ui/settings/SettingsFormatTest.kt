package com.shortshunter.app.ui.settings

import com.shortshunter.app.alert.AlertConfig
import com.shortshunter.app.settings.AppSettings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Locale

/** Pure Settings helpers: volume percent, preview availability, strict-mode minutes, emergency log (M17 §4). */
class SettingsFormatTest {

    @Test
    fun volumePercentRange_followsAppSettingsRange() {
        assertEquals(10..100, volumePercentRange())
        assertEquals(10..100, volumePercentRange(AppSettings.VOLUME_RANGE))
        assertEquals(0..50, volumePercentRange(0f..0.5f))
    }

    @Test
    fun volumePercent_roundTrips() {
        for (p in volumePercentRange() step 10) assertEquals(p, volumeToPercent(percentToVolume(p)))
        assertEquals(70, volumeToPercent(0.7f)) // 0.7f * 100 = 69.99999 → rounded, not truncated
        assertEquals(100, volumeToPercent(1.0f))
    }

    @Test
    fun previewBlock_alertFirst_thenCall_elseAvailable() {
        assertEquals(PreviewBlock.NONE, previewBlock(alertActive = false, inCall = false))
        assertEquals(PreviewBlock.CALL, previewBlock(alertActive = false, inCall = true))
        assertEquals(PreviewBlock.ALERT, previewBlock(alertActive = true, inCall = false))
        assertEquals(PreviewBlock.ALERT, previewBlock(alertActive = true, inCall = true))
    }

    @Test
    fun runOnce_runsTheActionOnlyOnce() {
        // FINAL_V1 B2 #1: onStopOrDispose runs on ON_STOP and again on dispose; the listener removal must not repeat.
        var calls = 0
        val remove = RunOnce { calls++ }
        assertEquals(0, calls)
        remove.run()
        remove.run()
        remove.run()
        assertEquals(1, calls)
        val next = RunOnce { calls++ } // a new registration after ON_START gets its own guard
        next.run()
        assertEquals(2, calls)
    }

    @Test
    fun strictWindowMinutes_wholeMinutes_fromAlertConfig() {
        // L-B3: the emergency and free-time captions quote AlertConfig().strictWindowMs (E4: 30 min).
        assertEquals(30, strictWindowMinutes(AlertConfig().strictWindowMs))
        assertEquals(1, strictWindowMinutes(119_999L))
        assertEquals(0, strictWindowMinutes(-60_000L))
    }

    @Test
    fun emergencyEntries_newestFirst_inLocaleShortStyle() {
        val zone = ZoneId.of("Asia/Seoul")
        val older = LocalDateTime.of(2026, 10, 20, 9, 5).atZone(zone).toInstant().toEpochMilli()
        val newer = LocalDateTime.of(2026, 10, 21, 21, 30).atZone(zone).toInstant().toEpochMilli()
        val expected = { locale: Locale, ms: Long ->
            DateTimeFormatter.ofLocalizedDateTime(FormatStyle.SHORT).withLocale(locale).withZone(zone)
                .format(Instant.ofEpochMilli(ms))
        }

        val en = formatEmergencyEntries(listOf(older, newer), zone, Locale.US)
        assertEquals(listOf(expected(Locale.US, newer), expected(Locale.US, older)), en)

        val ko = formatEmergencyEntries(listOf(older, newer), zone, Locale.KOREA)
        assertEquals(listOf(expected(Locale.KOREA, newer), expected(Locale.KOREA, older)), ko)
        assertNotEquals(en, ko) // localized, not one fixed pattern
    }

    @Test
    fun emergencyEntries_useTheGivenZone() {
        val ms = LocalDateTime.of(2026, 10, 21, 23, 30).atZone(ZoneId.of("UTC")).toInstant().toEpochMilli()
        val utc = formatEmergencyEntries(listOf(ms), ZoneId.of("UTC"), Locale.US).single()
        val seoul = formatEmergencyEntries(listOf(ms), ZoneId.of("Asia/Seoul"), Locale.US).single()
        assertNotEquals(utc, seoul) // 23:30 UTC = 08:30 next day in Seoul
    }

    @Test
    fun emergencyEntries_empty() {
        assertEquals(emptyList<String>(), formatEmergencyEntries(emptyList(), ZoneId.of("UTC"), Locale.US))
    }
}
