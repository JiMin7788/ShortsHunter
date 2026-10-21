package com.shortshunter.app.ui.home

import com.shortshunter.app.alert.AlertState
import com.shortshunter.app.settings.AppSettings

/** What the Home hero card says (04 §1.4 status first). Pure; [HomeScreen] maps it to strings and actions. */
internal sealed interface HeroStatus {
    /** Accessibility service off: nothing is detected. Error variant; tap opens accessibility settings. */
    data object Off : HeroStatus

    /** Service on, but every detection target is switched off. Error variant; tap opens Settings. */
    data object NoTargets : HeroStatus

    /** Service on and no alert running: protected; the card lists the watched apps. */
    data object Protected : HeroStatus

    /** A warning countdown is running (live from `ServiceStatus.alert`). */
    data object Warning : HeroStatus

    /** Today's free time is in use (D8, live). */
    data object Allowed : HeroStatus

    /** The siren is on; [stepsLeft] steps still to walk (live). */
    data class Siren(val stepsLeft: Int) : HeroStatus
}

/** Detection targets as named on Home, in Settings order. */
internal enum class WatchedApp { SHORTS, REELS, TIKTOK }

/** The detection targets whose toggle is on, in Settings order. */
internal fun watchedApps(settings: AppSettings): List<WatchedApp> = buildList {
    if (settings.youtubeEnabled) add(WatchedApp.SHORTS)
    if (settings.instagramEnabled) add(WatchedApp.REELS)
    if (settings.tiktokEnabled) add(WatchedApp.TIKTOK)
}

/**
 * Hero state: service off first; then a running siren, warning or free time (these can outlive a toggle change, so
 * they win over [targets]); then "no targets"; otherwise protected. Sleep-window alerts count as protected.
 */
internal fun heroStatus(serviceOn: Boolean, targets: List<WatchedApp>, alert: AlertState): HeroStatus = when {
    !serviceOn -> HeroStatus.Off
    alert is AlertState.Siren -> HeroStatus.Siren(alert.stepsRemaining.coerceAtLeast(0))
    alert is AlertState.Warning -> HeroStatus.Warning
    alert is AlertState.Allowed -> HeroStatus.Allowed
    targets.isEmpty() -> HeroStatus.NoTargets
    else -> HeroStatus.Protected
}

/** Which step-counting problem Home shows (L-B1, E6): none, the permission card, or the step-sensor card. */
internal enum class StepProblem { NONE, PERMISSION, SENSOR }

/**
 * L-B1 / FINAL_V1 A2 #2: without a step detector no siren can start whatever the permission says, so the sensor card
 * wins and the permission card is hidden (granting cannot help). Otherwise a missing permission shows its card.
 */
internal fun stepProblem(activityAllowed: Boolean, hasStepDetector: Boolean): StepProblem = when {
    !hasStepDetector -> StepProblem.SENSOR
    !activityAllowed -> StepProblem.PERMISSION
    else -> StepProblem.NONE
}

/**
 * Free time left today (D8): `max(0, allowance − today's watch time)`. Exact on Home because opening ShortsHunter
 * closes the current watch period (architecture §6.4). Negative inputs count as 0.
 */
internal fun freeTimeLeftMs(dailyAllowanceMin: Int, todayWatchMs: Long): Long =
    (dailyAllowanceMin.coerceAtLeast(0) * MINUTE_MS - todayWatchMs.coerceAtLeast(0L)).coerceAtLeast(0L)

/**
 * [ms] rounded up to the next whole minute (0 stays 0, negative counts as 0), so Home shows the same minutes as the
 * overlay's `AllowanceInfo` (`ceil(allowanceLeftMs / 60 000)`) instead of the truncated value.
 */
internal fun roundUpToMinute(ms: Long): Long {
    val v = ms.coerceAtLeast(0L)
    return (v + MINUTE_MS - 1) / MINUTE_MS * MINUTE_MS
}

private const val MINUTE_MS = 60_000L
