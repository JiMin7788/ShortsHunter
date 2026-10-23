package com.shortshunter.app.ui.home

import android.icu.text.ListFormatter
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.shortshunter.app.R
import com.shortshunter.app.alert.AlertConfig
import com.shortshunter.app.detect.ServiceStatus
import com.shortshunter.app.settings.AppSettings
import com.shortshunter.app.settings.EmergencyLog
import com.shortshunter.app.settings.EmergencyLogRepository
import com.shortshunter.app.stats.StatsMath
import com.shortshunter.app.stats.StatsRepository
import com.shortshunter.app.ui.Permissions
import com.shortshunter.app.ui.ads.AdBanner
import com.shortshunter.app.ui.components.HeroStatusCard
import com.shortshunter.app.ui.components.NavRow
import com.shortshunter.app.ui.components.SectionHeader
import com.shortshunter.app.ui.components.StatTile
import com.shortshunter.app.ui.components.StatusCard
import com.shortshunter.app.ui.components.formatDuration
import com.shortshunter.app.ui.stats.StatTileGrid
import com.shortshunter.app.ui.stats.TileSpec
import com.shortshunter.app.ui.stats.formatCount
import java.time.Instant
import java.time.ZoneId

/**
 * Home (04 §1.4 status first): protection hero (live alert state from [ServiceStatus]), setup problems only when
 * there are any, today's numbers, the streak, and links to Stats and Settings; the ad banner is the bottom bar (D16).
 * [resumeTick] changes on every activity resume and re-reads permission status and the current day.
 */
@Composable
fun HomeScreen(
    settings: AppSettings,
    resumeTick: Int,
    onOpenStats: () -> Unit,
    onOpenSettings: () -> Unit,
) {
    val context = LocalContext.current
    val locale = LocalConfiguration.current.locales[0]
    val statsRepo = remember(context) { StatsRepository.get(context) }
    val emergencyRepo = remember(context) { EmergencyLogRepository.get(context) }

    val alert by ServiceStatus.alert.collectAsState()
    val statsLoaded by statsRepo.loaded.collectAsState()
    val days by statsRepo.days.collectAsState()
    val firstEpochDay by statsRepo.firstEpochDay.collectAsState()
    val lastUncleanEpochDay by statsRepo.lastUncleanEpochDay.collectAsState()
    val emergencyEntries by emergencyRepo.entries.collectAsState()
    val emergencyLoaded by emergencyRepo.loaded.collectAsState()

    val a11yOn = remember(resumeTick) { Permissions.isAccessibilityEnabled(context) }
    val activityOn = remember(resumeTick) { Permissions.hasActivityRecognition(context) }
    val stepDetector = remember(context) { Permissions.hasStepDetector(context) }
    val batteryOn = remember(resumeTick) { Permissions.isIgnoringBatteryOptimizations(context) }
    // Re-read on resume (day rollover while in the background) and whenever the data changes.
    val nowMs = remember(resumeTick, days, emergencyEntries) { System.currentTimeMillis() }
    val zone = ZoneId.systemDefault()
    val todayEpochDay = Instant.ofEpochMilli(nowMs).atZone(zone).toLocalDate().toEpochDay()

    val openA11y: () -> Unit = { Permissions.open(context, Permissions.accessibilitySettingsIntent()) }
    val openAppDetails: () -> Unit = {
        Permissions.open(context, Permissions.appDetailsSettingsIntent(context.packageName))
    }
    val openBattery: () -> Unit = { Permissions.open(context, Permissions.batteryOptimizationSettingsIntent()) }

    Scaffold(bottomBar = { AdBanner() }) { innerPadding ->
        Column(
            Modifier.fillMaxSize().padding(innerPadding).verticalScroll(rememberScrollState()).padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                stringResource(R.string.app_name),
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Bold,
            )

            // 1. Protection status.
            val targets = watchedApps(settings)
            when (val hero = heroStatus(a11yOn, targets, alert)) {
                HeroStatus.Off -> HeroStatusCard(
                    active = false,
                    title = stringResource(R.string.home_hero_off_title),
                    body = stringResource(R.string.home_hero_off_body),
                    onClick = openA11y,
                )
                HeroStatus.NoTargets -> HeroStatusCard(
                    active = false,
                    title = stringResource(R.string.home_hero_no_targets_title),
                    body = stringResource(R.string.home_hero_no_targets_body),
                    onClick = onOpenSettings,
                )
                HeroStatus.Protected -> {
                    val names = targets.map { stringResource(it.nameRes()) }
                    HeroStatusCard(
                        active = true,
                        title = stringResource(R.string.home_hero_protected_title),
                        body = stringResource(
                            R.string.home_hero_protected_body,
                            ListFormatter.getInstance(locale).format(names),
                        ),
                    )
                }
                HeroStatus.Warning -> HeroStatusCard(
                    active = true,
                    title = stringResource(R.string.home_hero_warning_title),
                    body = stringResource(R.string.home_hero_warning_body),
                )
                HeroStatus.Allowed -> HeroStatusCard(
                    active = true,
                    title = stringResource(R.string.home_hero_allowed_title),
                    body = stringResource(R.string.home_hero_allowed_body),
                )
                is HeroStatus.Siren -> HeroStatusCard(
                    active = true,
                    title = stringResource(R.string.home_hero_siren_title),
                    body = pluralStringResource(R.plurals.home_hero_siren_body, hero.stepsLeft, hero.stepsLeft),
                )
            }

            // 2. Setup problems only.
            when (stepProblem(activityOn, stepDetector)) {
                StepProblem.PERMISSION -> StatusCard(
                    label = stringResource(R.string.home_problem_activity_label),
                    value = stringResource(R.string.home_problem_activity_value),
                    ok = false,
                    onClick = openAppDetails,
                )
                // Hardware: nothing to fix, so no tap action (04 §1 design = function).
                StepProblem.SENSOR -> StatusCard(
                    label = stringResource(R.string.home_problem_sensor_label),
                    value = stringResource(R.string.home_problem_sensor_value),
                    ok = false,
                )
                StepProblem.NONE -> Unit
            }
            if (!batteryOn) {
                StatusCard(
                    label = stringResource(R.string.home_problem_battery_label),
                    value = stringResource(R.string.home_problem_battery_value),
                    ok = false,
                    onClick = openBattery,
                )
            }

            // 3. Today + 4. streak, once the stored stats are read (no zeros flash at cold start).
            if (statsLoaded) {
                SectionHeader(stringResource(R.string.home_today_header))
                val today = remember(days, nowMs) { statsRepo.today(nowMs) }
                val tiles = mutableListOf(
                    TileSpec(formatDuration(today.watchMs), stringResource(R.string.stats_tile_watch_time)),
                    TileSpec(
                        formatCount(today.sessions, locale),
                        pluralStringResource(R.plurals.stats_tile_sessions, today.sessions),
                    ),
                    TileSpec(
                        formatCount(today.resisted, locale),
                        pluralStringResource(R.plurals.stats_tile_resisted, today.resisted),
                        positive = true,
                    ),
                    TileSpec(
                        formatCount(today.sirens, locale),
                        pluralStringResource(R.plurals.stats_tile_sirens, today.sirens),
                    ),
                    TileSpec(
                        formatCount(today.stepsWalked, locale),
                        pluralStringResource(R.plurals.stats_tile_steps, today.stepsWalked),
                    ),
                )
                if (settings.dailyAllowanceMin > 0) {
                    tiles += TileSpec(
                        formatDuration(roundUpToMinute(freeTimeLeftMs(settings.dailyAllowanceMin, today.watchMs))),
                        stringResource(R.string.home_tile_free_time_left),
                    )
                }
                if (emergencyLoaded) {
                    // Display count from the log entries (never the fail-closed usedToday()).
                    val used = EmergencyLog.countOnDay(emergencyEntries, nowMs, zone)
                    tiles += TileSpec(
                        stringResource(R.string.home_fraction, used, AlertConfig().emergencyDailyLimit),
                        stringResource(R.string.home_tile_emergency_today),
                    )
                }
                StatTileGrid(tiles)

                firstEpochDay?.let { first ->
                    val streak = StatsMath.currentStreak(days, todayEpochDay, first, lastUncleanEpochDay)
                    StatTile(
                        value = pluralStringResource(R.plurals.home_streak_value, streak, streak),
                        label = stringResource(R.string.home_streak_label),
                        positive = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }

            // 5. Navigation.
            Column {
                NavRow(label = stringResource(R.string.home_nav_stats), onClick = onOpenStats)
                NavRow(label = stringResource(R.string.home_nav_settings), onClick = onOpenSettings)
            }
        }
    }
}

@StringRes
private fun WatchedApp.nameRes(): Int = when (this) {
    WatchedApp.SHORTS -> R.string.home_app_shorts
    WatchedApp.REELS -> R.string.home_app_reels
    WatchedApp.TIKTOK -> R.string.home_app_tiktok
}
