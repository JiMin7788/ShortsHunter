package com.shortshunter.app.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import com.shortshunter.app.R

/**
 * Localized duration (05 §3): `duration_hm` ("1h 5m") from one hour up, else the `duration_m` plural ("45 minutes").
 * Seconds are truncated; negative input counts as 0.
 */
@Composable
fun formatDuration(ms: Long): String {
    val (hours, minutes) = durationParts(ms)
    return if (hours > 0) {
        stringResource(R.string.duration_hm, hours, minutes)
    } else {
        pluralStringResource(R.plurals.duration_m, minutes, minutes)
    }
}

/** Splits [ms] into whole (hours, minutes-within-hour); negative → (0, 0), hours capped at [Int.MAX_VALUE]. */
internal fun durationParts(ms: Long): Pair<Int, Int> {
    val totalMinutes = ms.coerceAtLeast(0L) / 60_000L
    val hours = (totalMinutes / 60L).coerceAtMost(Int.MAX_VALUE.toLong()).toInt()
    return hours to (totalMinutes % 60L).toInt()
}
