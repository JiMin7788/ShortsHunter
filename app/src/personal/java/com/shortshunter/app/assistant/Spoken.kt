package com.shortshunter.app.assistant

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.TemporalAdjusters

private val HOURS = listOf("열두", "열한", "열", "아홉", "여덟", "일곱", "여섯", "다섯", "네", "세", "두", "한")
private val TIME = Regex(
    "(?:(오전|오후|아침|새벽|점심|낮|저녁|밤)(?:에)?\\s*)?" +
        "(?:(\\d{1,2}):(\\d{2})|(\\d{1,2}|${HOURS.joinToString("|")})\\s*시(?:\\s*(\\d{1,2})\\s*분|\\s*(반))?)(?:에|까지|마다)?(?=\\s|$)",
)
private val EVERY_DAY = Regex("(?:^|\\s)(?:매일|날마다)(?:마다)?(?=\\s|$)")
private const val END = "(?:까지는|까지|에|날)?(?=\\s|$)"
private val DAYS_WORD = Regex("(?:^|\\s)(오늘|내일모레|내일|모레|글피)$END")
private val IN_DAYS = Regex("(?:^|\\s)(\\d{1,3})\\s*(일|주|주일)\\s*(?:뒤|후)$END")
private val WEEKDAY = Regex("(?:^|\\s)(?:(이번|다음)\\s*주\\s*)?([월화수목금토일])요일$END")
private val MONTH_DAY = Regex("(?:^|\\s)(\\d{1,2})월\\s*(\\d{1,2})일$END")
private val REQUEST = Regex(
    "\\s*(?:(?:할\\s?일|체크리스트)(?:에|로|으로)?\\s*)?(?:추가|등록|저장|기록|넣어)(?:\\s*해)?\\s*(?:줘|주세요|줘요)?[.!]?$",
)
private val AND = Regex("\\s+그리고\\s+|\\n")

/**
 * Turns spoken Korean into [addLines] lines, one per sentence part joined with "그리고": "매일 아침 7시 반에 물
 * 마시기" → `매일 07:30 물 마시기`, "내일까지 과제 제출 추가해 줘" → `2026-12-26 과제 제출`. What it does not
 * recognise stays as text; the owner sees and can correct the lines before they are added.
 */
fun spokenLines(spoken: String, today: LocalDate): String =
    spoken.split(AND).map { spokenLine(it, today) }.filter { it.isNotEmpty() }.joinToString("\n")

private fun spokenLine(part: String, today: LocalDate): String {
    val text = part.trim().replace(REQUEST, "")
    val daily = EVERY_DAY.find(text)
    if (daily != null) {
        val rest = text.removeRange(daily.range)
        val time = TIME.find(rest) ?: return tidy(text)
        val minute = minuteOf(time) ?: return tidy(text)
        return "매일 %02d:%02d ".format(java.util.Locale.ROOT, minute / 60, minute % 60) + tidy(rest.removeRange(time.range))
    }
    val (range, date) = findDate(text, today) ?: return tidy(text)
    val rest = tidy(text.removeRange(range))
    return if (rest.isEmpty()) tidy(text) else "$date $rest"
}

private fun tidy(s: String) = s.trim().trim(',', '.').replace(Regex("\\s+"), " ")

/** Minute of the day; null when out of range. Without 오전/오후 the hour is taken as said. */
private fun minuteOf(m: MatchResult): Int? {
    val (part, h1, m1, h2, m2, half) = m.destructured
    val said = h1.ifEmpty { h2 }
    val hour = said.toIntOrNull() ?: (12 - HOURS.indexOf(said))
    val minute = if (half.isNotEmpty()) 30 else m1.ifEmpty { m2 }.ifEmpty { "0" }.toInt()
    val hour24 = when (part) {
        "오후", "저녁" -> if (hour < 12) hour + 12 else hour
        "밤" -> if (hour == 12) 0 else if (hour in 5..11) hour + 12 else hour
        "점심", "낮" -> if (hour in 1..5) hour + 12 else hour
        "오전", "아침", "새벽" -> if (hour == 12) 0 else hour
        else -> hour
    }
    return if (hour24 in 0..23 && minute in 0..59) hour24 * 60 + minute else null
}

private fun findDate(text: String, today: LocalDate): Pair<IntRange, LocalDate>? {
    DAYS_WORD.find(text)?.let {
        val days = when (it.groupValues[1]) { "오늘" -> 0L; "내일" -> 1L; "글피" -> 3L; else -> 2L }
        return it.range to today.plusDays(days)
    }
    IN_DAYS.find(text)?.let {
        val n = it.groupValues[1].toLong()
        return it.range to if (it.groupValues[2] == "일") today.plusDays(n) else today.plusWeeks(n)
    }
    WEEKDAY.find(text)?.let {
        val day = DayOfWeek.of("월화수목금토일".indexOf(it.groupValues[2]) + 1)
        val monday = today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
        return it.range to when (it.groupValues[1]) {
            "이번" -> monday.with(TemporalAdjusters.nextOrSame(day))
            "다음" -> monday.plusWeeks(1).with(TemporalAdjusters.nextOrSame(day))
            else -> today.with(TemporalAdjusters.nextOrSame(day))
        }
    }
    MONTH_DAY.find(text)?.let {
        val month = it.groupValues[1].toInt()
        val day = it.groupValues[2].toInt()
        val date = runCatching { LocalDate.of(today.year, month, day) }.getOrNull() ?: return null
        return it.range to if (date < today) date.plusYears(1) else date
    }
    return null
}
