package com.shortshunter.app.ui.settings

import com.shortshunter.app.settings.AppSettings
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Locale
import kotlin.math.roundToInt

/** Siren volume slider range in whole percent, from [AppSettings.VOLUME_RANGE] (0.1..1.0 → 10..100). */
internal fun volumePercentRange(range: ClosedFloatingPointRange<Float> = AppSettings.VOLUME_RANGE): IntRange =
    volumeToPercent(range.start)..volumeToPercent(range.endInclusive)

/** Volume (0..1) → whole percent, rounded. */
internal fun volumeToPercent(volume: Float): Int = (volume * 100).roundToInt()

/** Whole percent → volume (0..1). */
internal fun percentToVolume(percent: Int): Float = percent / 100f

/** Strict-mode window (E4, `AlertConfig.strictWindowMs`) in whole minutes, for the Settings captions. */
internal fun strictWindowMinutes(strictWindowMs: Long): Int = (strictWindowMs.coerceAtLeast(0L) / 60_000L).toInt()

/**
 * Emergency-unlock log rows for display: newest first, each in the locale's SHORT date-time style
 * (05 §3: `DateTimeFormatter.ofLocalizedDateTime(FormatStyle.SHORT)`, no fixed pattern).
 */
internal fun formatEmergencyEntries(entries: List<Long>, zone: ZoneId, locale: Locale): List<String> {
    val formatter = DateTimeFormatter.ofLocalizedDateTime(FormatStyle.SHORT).withLocale(locale).withZone(zone)
    return entries.sortedDescending().map { formatter.format(Instant.ofEpochMilli(it)) }
}
