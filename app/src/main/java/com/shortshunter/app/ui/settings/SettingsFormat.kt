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

/** Why the alert preview (F7) cannot play right now; anything but [NONE] disables the button with a caption. */
internal enum class PreviewBlock { NONE, ALERT, CALL }

/**
 * A running warning or siren ([alertActive]) is reported first (unchanged M17 caption), then a ringing or active call
 * ([inCall], P4: `AlertPreview` refuses to play then); otherwise the preview is available.
 */
internal fun previewBlock(alertActive: Boolean, inCall: Boolean): PreviewBlock = when {
    alertActive -> PreviewBlock.ALERT
    inCall -> PreviewBlock.CALL
    else -> PreviewBlock.NONE
}

/**
 * Runs [action] on the first [run] only; later calls do nothing. Guards cleanup that a lifecycle effect may call twice
 * (`LifecycleStartEffect.onStopOrDispose` runs on ON_STOP and again on dispose). Main thread, not synchronized.
 */
internal class RunOnce(private val action: () -> Unit) {
    private var done = false

    /** Runs the action unless it already ran. */
    fun run() {
        if (done) return
        done = true
        action()
    }
}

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
