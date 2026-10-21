package com.shortshunter.app.ui.home

import com.shortshunter.app.alert.AlertState
import com.shortshunter.app.settings.AppSettings
import org.junit.Assert.assertEquals
import org.junit.Test

/** Pure Home logic: hero state, watched apps, free time left (M17 §2). */
class HomeStatusTest {

    private val all = listOf(WatchedApp.SHORTS, WatchedApp.REELS, WatchedApp.TIKTOK)

    // ---- heroStatus ----

    @Test
    fun serviceOff_isOff_whateverTheAlertState() {
        assertEquals(HeroStatus.Off, heroStatus(false, all, AlertState.Idle))
        assertEquals(HeroStatus.Off, heroStatus(false, all, AlertState.Siren(50)))
        assertEquals(HeroStatus.Off, heroStatus(false, emptyList(), AlertState.Idle))
    }

    @Test
    fun serviceOn_idleOrSleep_isProtected() {
        assertEquals(HeroStatus.Protected, heroStatus(true, all, AlertState.Idle))
        assertEquals(HeroStatus.Protected, heroStatus(true, listOf(WatchedApp.TIKTOK), AlertState.SleepAlert))
    }

    @Test
    fun liveAlertStates_areShown() {
        assertEquals(HeroStatus.Siren(42), heroStatus(true, all, AlertState.Siren(42)))
        assertEquals(HeroStatus.Warning, heroStatus(true, all, AlertState.Warning(deadlineMs = 1_000L)))
        assertEquals(HeroStatus.Allowed, heroStatus(true, all, AlertState.Allowed(untilMs = 1_000L)))
    }

    @Test
    fun runningAlert_winsOverNoTargets() {
        assertEquals(HeroStatus.Siren(10), heroStatus(true, emptyList(), AlertState.Siren(10)))
        assertEquals(HeroStatus.Warning, heroStatus(true, emptyList(), AlertState.Warning(0L)))
    }

    @Test
    fun noTargets_isNoTargets() {
        assertEquals(HeroStatus.NoTargets, heroStatus(true, emptyList(), AlertState.Idle))
    }

    @Test
    fun negativeStepsRemaining_isShownAsZero() {
        assertEquals(HeroStatus.Siren(0), heroStatus(true, all, AlertState.Siren(-3)))
    }

    // ---- watchedApps ----

    @Test
    fun watchedApps_followTogglesInSettingsOrder() {
        assertEquals(all, watchedApps(AppSettings()))
        assertEquals(
            listOf(WatchedApp.SHORTS, WatchedApp.TIKTOK),
            watchedApps(AppSettings(instagramEnabled = false)),
        )
        assertEquals(
            listOf(WatchedApp.REELS),
            watchedApps(AppSettings(youtubeEnabled = false, tiktokEnabled = false)),
        )
        assertEquals(
            emptyList<WatchedApp>(),
            watchedApps(AppSettings(youtubeEnabled = false, instagramEnabled = false, tiktokEnabled = false)),
        )
    }

    // ---- freeTimeLeftMs ----

    @Test
    fun freeTimeLeft_isAllowanceMinusWatchTime() {
        assertEquals(30 * 60_000L, freeTimeLeftMs(30, 0L))
        assertEquals(20 * 60_000L - 1_500L, freeTimeLeftMs(20, 1_500L))
        assertEquals(1L, freeTimeLeftMs(1, 59_999L))
    }

    @Test
    fun freeTimeLeft_neverNegative() {
        assertEquals(0L, freeTimeLeftMs(10, 10 * 60_000L))
        assertEquals(0L, freeTimeLeftMs(10, 3 * 60 * 60_000L))
    }

    @Test
    fun roundUpToMinute_ceilsPartialMinutes() {
        assertEquals(0L, roundUpToMinute(0L))
        assertEquals(60_000L, roundUpToMinute(1L))
        assertEquals(60_000L, roundUpToMinute(59_999L))
        assertEquals(60_000L, roundUpToMinute(60_000L))
        assertEquals(120_000L, roundUpToMinute(60_001L))
        assertEquals(0L, roundUpToMinute(-5_000L))
    }

    @Test
    fun freeTimeLeft_roundedUp_matchesOverlayCeilMinutes() {
        // 20 min allowance, 19 min 30 s watched → 30 s left → overlay says 1 minute, so does Home.
        assertEquals(60_000L, roundUpToMinute(freeTimeLeftMs(20, 19 * 60_000L + 30_000L)))
        assertEquals(5 * 60_000L, roundUpToMinute(freeTimeLeftMs(10, 5 * 60_000L)))
    }

    @Test
    fun freeTimeLeft_offOrInvalidInputs() {
        assertEquals(0L, freeTimeLeftMs(0, 0L))
        assertEquals(0L, freeTimeLeftMs(-5, 0L))
        assertEquals(120 * 60_000L, freeTimeLeftMs(120, -1_000L))
    }

    // ---- stepProblem (L-B1, FINAL_V1 A2 #2) ----

    @Test
    fun stepProblem_noDetector_isSensorCardOnly_whateverThePermission() {
        assertEquals(StepProblem.SENSOR, stepProblem(activityAllowed = true, hasStepDetector = false))
        // Denied + no detector: granting cannot help, so the permission card is hidden.
        assertEquals(StepProblem.SENSOR, stepProblem(activityAllowed = false, hasStepDetector = false))
    }

    @Test
    fun stepProblem_withDetector_permissionCardOnlyWhenDenied() {
        assertEquals(StepProblem.PERMISSION, stepProblem(activityAllowed = false, hasStepDetector = true))
        assertEquals(StepProblem.NONE, stepProblem(activityAllowed = true, hasStepDetector = true))
    }
}
