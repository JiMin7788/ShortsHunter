package com.shortshunter.app.ui.stats

import android.icu.text.ListFormatter
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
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
import androidx.compose.ui.unit.dp
import com.shortshunter.app.R
import com.shortshunter.app.stats.DailyStats
import com.shortshunter.app.stats.StatsMath
import com.shortshunter.app.stats.StatsRepository
import com.shortshunter.app.ui.components.AppTopBar
import com.shortshunter.app.ui.components.SectionHeader
import com.shortshunter.app.ui.components.WeeklyBarChart
import com.shortshunter.app.ui.components.durationParts
import com.shortshunter.app.ui.components.formatDuration
import java.time.LocalDate
import java.time.format.TextStyle

/**
 * Stats (F5): 7-day watch-time chart with an accessible description, 7-day totals, current and best streak (D10).
 * Shows an empty state until any counter is non-zero. Data from [StatsRepository]; [resumeTick] re-reads the
 * current day on every activity resume.
 */
@Composable
fun StatsScreen(resumeTick: Int, onBack: () -> Unit) {
    val context = LocalContext.current
    val repo = remember(context) { StatsRepository.get(context) }
    val loaded by repo.loaded.collectAsState()
    val days by repo.days.collectAsState()
    val firstEpochDay by repo.firstEpochDay.collectAsState()
    val lastUncleanEpochDay by repo.lastUncleanEpochDay.collectAsState()
    val bestStreakEver by repo.bestStreakEver.collectAsState()
    // Re-read on resume and whenever the data changes (e.g. the first add after midnight while open).
    val todayEpochDay = remember(resumeTick, days) { LocalDate.now().toEpochDay() }

    Scaffold(topBar = { AppTopBar(title = stringResource(R.string.stats_title), onBack = onBack) }) { innerPadding ->
        Column(
            Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (loaded) {
                if (hasData(days)) {
                    WeekSection(lastWeek(days, todayEpochDay))
                } else {
                    Text(
                        text = stringResource(R.string.stats_empty),
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                firstEpochDay?.let { first ->
                    val current = StatsMath.currentStreak(days, todayEpochDay, first, lastUncleanEpochDay)
                    val best = StatsMath.bestStreak(days, todayEpochDay, first, lastUncleanEpochDay, bestStreakEver)
                    SectionHeader(stringResource(R.string.stats_streak_header))
                    StatTileGrid(
                        listOf(
                            TileSpec(
                                pluralStringResource(R.plurals.stats_streak_days, current, current),
                                stringResource(R.string.stats_streak_current),
                                positive = true,
                            ),
                            TileSpec(
                                pluralStringResource(R.plurals.stats_streak_days, best, best),
                                stringResource(R.string.stats_streak_best),
                                positive = true,
                            ),
                        ),
                    )
                    Text(
                        text = stringResource(R.string.stats_streak_caption),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

/** "Last 7 days": chart of watch minutes with each day's value above its bar (last bar = today), 7-day totals. */
@Composable
private fun WeekSection(week: List<DailyStats>) {
    val locale = LocalConfiguration.current.locales[0]
    val chart = weekChart(week)
    val dayDescriptions = weekdayNames(chart.epochDays, TextStyle.FULL, locale).zip(week).map { (name, day) ->
        stringResource(R.string.stats_chart_day, name, formatDuration(day.watchMs))
    }
    val totals = StatsMath.totals(week)

    SectionHeader(stringResource(R.string.stats_week_header))
    Text(
        text = stringResource(R.string.stats_chart_title),
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    WeeklyBarChart(
        values = chart.minutes,
        labels = weekdayNames(chart.epochDays, TextStyle.NARROW, locale),
        highlightLast = chart.highlightLast,
        contentDescription = stringResource(
            R.string.stats_chart_description,
            ListFormatter.getInstance(locale).format(dayDescriptions),
        ),
        valueLabels = chart.watchMs.map { chartValue(it) },
    )
    StatTileGrid(
        listOf(
            TileSpec(formatDuration(totals.watchMs), stringResource(R.string.stats_tile_watch_time)),
            TileSpec(
                formatCount(totals.sessions, locale),
                pluralStringResource(R.plurals.stats_tile_sessions, totals.sessions),
            ),
            TileSpec(
                formatCount(totals.resisted, locale),
                pluralStringResource(R.plurals.stats_tile_resisted, totals.resisted),
                positive = true,
            ),
            TileSpec(
                formatCount(totals.sirens, locale),
                pluralStringResource(R.plurals.stats_tile_sirens, totals.sirens),
            ),
            TileSpec(
                formatCount(totals.stepsWalked, locale),
                pluralStringResource(R.plurals.stats_tile_steps, totals.stepsWalked),
            ),
            TileSpec(
                formatCount(totals.emergencyUnlocks, locale),
                pluralStringResource(R.plurals.stats_tile_emergency, totals.emergencyUnlocks),
            ),
        ),
    )
}

/**
 * Compact watch time above a chart bar ("45m", "1h 5m"; seconds truncated like [formatDuration]): a bar slot is
 * one seventh of the width, too narrow for "45 minutes".
 */
@Composable
private fun chartValue(ms: Long): String {
    val (hours, minutes) = durationParts(ms)
    return if (hours > 0) {
        stringResource(R.string.stats_chart_value_hm, hours, minutes)
    } else {
        stringResource(R.string.stats_chart_value_m, minutes)
    }
}
