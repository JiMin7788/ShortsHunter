package com.shortshunter.app.ui.stats

import com.shortshunter.app.stats.DailyStats
import com.shortshunter.app.stats.StatsMath
import java.text.NumberFormat
import java.time.LocalDate
import java.time.format.TextStyle
import java.util.Locale

/** Days shown by the Stats chart and totals (today and the 6 days before it). */
internal const val WEEK_DAYS = 7

/** Input for `WeeklyBarChart`: one entry per day, oldest first, the last one is today. */
internal data class WeekChart(
    val epochDays: List<Long>,
    /** Watch time per day in minutes (fractional, so short sessions still draw a bar). */
    val minutes: List<Float>,
    /** Watch time per day in ms (never negative): the value printed above each bar (L-B7). */
    val watchMs: List<Long>,
    /** 04 §2: today's bar uses the success color when today had no siren. */
    val highlightLast: Boolean,
)

/** Exactly [WEEK_DAYS] rows ending at [todayEpochDay], oldest first; days without a row are zero rows. */
internal fun lastWeek(days: List<DailyStats>, todayEpochDay: Long): List<DailyStats> =
    StatsMath.lastNDays(days, todayEpochDay, WEEK_DAYS)

/** Maps the rows of [lastWeek] to chart input. */
internal fun weekChart(week: List<DailyStats>): WeekChart = WeekChart(
    epochDays = week.map { it.epochDay },
    minutes = week.map { it.watchMs.coerceAtLeast(0L) / MINUTE_MS },
    watchMs = week.map { it.watchMs.coerceAtLeast(0L) },
    highlightLast = week.lastOrNull()?.sirens == 0,
)

/** Localized weekday name of each epoch day (05 §3: `DayOfWeek.getDisplayName(style, locale)`). */
internal fun weekdayNames(epochDays: List<Long>, style: TextStyle, locale: Locale): List<String> =
    epochDays.map { LocalDate.ofEpochDay(it).dayOfWeek.getDisplayName(style, locale) }

/** True once any day has a non-zero counter (false → the Stats empty state). */
internal fun hasData(days: List<DailyStats>): Boolean = days.any { it != DailyStats(it.epochDay) }

/** A count with the locale's digit grouping (e.g. 1,234). */
internal fun formatCount(n: Int, locale: Locale): String = NumberFormat.getIntegerInstance(locale).format(n)

private const val MINUTE_MS = 60_000f
