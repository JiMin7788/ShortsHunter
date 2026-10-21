package com.shortshunter.app.ui.stats

import com.shortshunter.app.stats.DailyStats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.format.TextStyle
import java.util.Locale

/** Pure Stats helpers: 7-day window, chart mapping, weekday labels, empty state, counts (M17 §3). */
class StatsFormatTest {

    // 2026-10-21 is a Wednesday.
    private val today = LocalDate.of(2026, 10, 21).toEpochDay()

    @Test
    fun lastWeek_isSevenDaysEndingToday_withZeroRowsForGaps() {
        val days = listOf(
            DailyStats(today - 10, sessions = 9), // outside the window
            DailyStats(today - 6, sessions = 1),
            DailyStats(today, sessions = 2),
        )
        val week = lastWeek(days, today)
        assertEquals((today - 6..today).toList(), week.map { it.epochDay })
        assertEquals(listOf(1, 0, 0, 0, 0, 0, 2), week.map { it.sessions })
    }

    @Test
    fun weekChart_mapsWatchMsToMinutes_oldestFirst() {
        val week = lastWeek(
            listOf(
                DailyStats(today - 6, watchMs = 90_000L),
                DailyStats(today - 1, watchMs = 30 * 60_000L),
                DailyStats(today, watchMs = 15_000L),
            ),
            today,
        )
        val chart = weekChart(week)
        assertEquals((today - 6..today).toList(), chart.epochDays)
        assertEquals(listOf(1.5f, 0f, 0f, 0f, 0f, 30f, 0.25f), chart.minutes)
    }

    @Test
    fun weekChart_highlightsTodayOnlyWithoutSiren() {
        val clean = weekChart(lastWeek(listOf(DailyStats(today - 1, sirens = 3)), today))
        assertTrue(clean.highlightLast)
        val siren = weekChart(lastWeek(listOf(DailyStats(today, sirens = 1)), today))
        assertFalse(siren.highlightLast)
    }

    @Test
    fun weekChart_negativeWatchMs_countsAsZero() {
        assertEquals(0f, weekChart(listOf(DailyStats(today, watchMs = -5L))).minutes.single())
        assertEquals(0L, weekChart(listOf(DailyStats(today, watchMs = -5L))).watchMs.single())
    }

    @Test
    fun weekChart_valueLabelSource_isEachDaysWatchMs_alignedWithBars() {
        // L-B7: one value per bar, same order (oldest first, last = today).
        val week = lastWeek(
            listOf(DailyStats(today - 6, watchMs = 90_000L), DailyStats(today, watchMs = 65 * 60_000L)),
            today,
        )
        val chart = weekChart(week)
        assertEquals(listOf(90_000L, 0L, 0L, 0L, 0L, 0L, 65 * 60_000L), chart.watchMs)
        assertEquals(chart.minutes.size, chart.watchMs.size)
    }

    @Test
    fun weekdayNames_areLocalized() {
        val days = (today - 6..today).toList() // Thu .. Wed
        assertEquals(listOf("T", "F", "S", "S", "M", "T", "W"), weekdayNames(days, TextStyle.NARROW, Locale.ENGLISH))
        assertEquals(listOf("목", "금", "토", "일", "월", "화", "수"), weekdayNames(days, TextStyle.NARROW, Locale.KOREAN))
        assertEquals("Wednesday", weekdayNames(listOf(today), TextStyle.FULL, Locale.ENGLISH).single())
        assertEquals("수요일", weekdayNames(listOf(today), TextStyle.FULL, Locale.KOREAN).single())
    }

    @Test
    fun hasData_falseForNoRowsOrOnlyZeroRows() {
        assertFalse(hasData(emptyList()))
        assertFalse(hasData(listOf(DailyStats(today), DailyStats(today - 1))))
    }

    @Test
    fun hasData_trueForAnyNonZeroCounter() {
        assertTrue(hasData(listOf(DailyStats(today, watchMs = 1L))))
        assertTrue(hasData(listOf(DailyStats(today - 80, emergencyUnlocks = 1))))
        assertTrue(hasData(listOf(DailyStats(today), DailyStats(today - 1, resisted = 1))))
    }

    @Test
    fun formatCount_usesLocaleGrouping() {
        assertEquals("0", formatCount(0, Locale.US))
        assertEquals("1,234", formatCount(1_234, Locale.US))
        assertEquals("1,234", formatCount(1_234, Locale.KOREA))
        assertEquals("1.234", formatCount(1_234, Locale.GERMANY))
    }

    // ---- chart value form (N4) ----

    @Test
    fun chartValueForm_minutesUnderAnHour_hoursOnlyFromTen() {
        assertEquals(ChartValueForm.MINUTES, chartValueForm(0, oneLineFits = false))
        assertEquals(ChartValueForm.MINUTES, chartValueForm(0, oneLineFits = true))
        assertEquals(ChartValueForm.HOURS, chartValueForm(HOURS_THRESHOLD, oneLineFits = true))
        assertEquals(ChartValueForm.HOURS, chartValueForm(23, oneLineFits = false))
    }

    @Test
    fun chartValueForm_oneToNineHours_oneLineOnlyWhenItFits() {
        assertEquals(ChartValueForm.HOURS_MINUTES, chartValueForm(1, oneLineFits = true))
        assertEquals(ChartValueForm.HOURS_MINUTES_STACKED, chartValueForm(1, oneLineFits = false))
        assertEquals(ChartValueForm.HOURS_MINUTES_STACKED, chartValueForm(HOURS_THRESHOLD - 1, oneLineFits = false))
    }
}
