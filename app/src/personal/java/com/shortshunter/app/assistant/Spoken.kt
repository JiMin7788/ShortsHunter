package com.shortshunter.app.assistant

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.temporal.TemporalAdjusters

private val HOURS = listOf("열두", "열한", "열", "아홉", "여덟", "일곱", "여섯", "다섯", "네", "세", "두", "한")
private const val NUMBER = "\\d{1,3}|한|두|세|네"
private val TIME = Regex(
    "(?<!\\S)(?:(오전|오후|아침|새벽|점심|낮|저녁|밤)(?:에)?\\s*)?" +
        "(?:(\\d{1,2}):(\\d{2})|(\\d{1,2}|${HOURS.joinToString("|")})\\s*시(?:\\s*(\\d{1,2})\\s*분|\\s*(반))?)" +
        "(?:에|까지|마다|쯤|부터)?(?=\\s|$)",
)
private val LEAD = Regex("(?<!\\S)(?:($NUMBER)\\s*시간\\s*)?(?:(\\d{1,3})\\s*분\\s*)?(?<=[간분]|[간분]\\s)전(?:에|부터)?(?=\\s|$)")
private val IN_A_WHILE = Regex("(?<!\\S)($NUMBER)\\s*(분|시간)\\s*(?:뒤|후|있다가)(?:에)?(?=\\s|$)")
private val REPEAT = Regex(
    "(?<!\\S)(?:(매일|날마다|평일|주말)(?:마다|에는|에)?" +
        "|매주\\s+((?:[$WEEKDAYS_KO]요일[\\s,]*)+|[$WEEKDAYS_KO]{1,7})(?:마다|에)?)(?=\\s|$)",
)
private val WHEN_DONE = Regex(
    "^(.+?)(?:을|를|이|가)?\\s*(?:끝나면|끝내면|완료하면|마치면|끝나고|끝내고|하고\\s*나서|하고\\s*나면)\\s+" +
        "(?:($NUMBER)\\s*(분|시간)\\s*(?:뒤|후|있다가)(?:에)?\\s+)?(.+)$",
)
private const val END = "(?:까지는|까지|에|날)?(?=\\s|$)"
private val DAYS_WORD = Regex("(?<!\\S)(오늘|내일모레|내일|모레|글피)$END")
private val IN_DAYS = Regex("(?<!\\S)(\\d{1,3})\\s*(일|주|주일)\\s*(?:뒤|후)$END")
private val WEEKDAY = Regex("(?<!\\S)(?:(이번|다음)\\s*주\\s*)?([$WEEKDAYS_KO])요일$END")
private val MONTH_DAY = Regex("(?<!\\S)(\\d{1,2})월\\s*(\\d{1,2})일$END")
private const val PLEASE = "(?:줘요|줘|주세요)[.!]?"
private val REQUEST = Regex(
    "\\s*(?:(?:할\\s?일|체크리스트)(?:에|로|으로)?\\s*)?(?:알람|알림)?\\s*" +
        "(?:(?:추가|등록|저장|기록|넣어)(?:\\s*해)?\\s*(?:$PLEASE)?|(?:알려|깨워|맞춰|울려|설정\\s*해)\\s*$PLEASE)$",
)
private val ALARM_WORD = Regex("\\s*(?:알람|알림)$")
private val AND = Regex("\\s+그리고\\s+|\\n")

/**
 * Turns spoken Korean into [addLines] lines, one per part joined with "그리고": "평일 아침 7시 반에 물 마시기" →
 * `평일 07:30 물 마시기`, "내일 오후 3시 기차 30분 전에 알려 줘" → `알람 2026-12-26 15:00 30분전 기차`, "운동 끝나면
 * 30분 뒤 보충" → `조건 운동 완료 30분뒤 보충`. Without a date it is for today; "언젠가 …" stays undated. What it does not recognise stays as text; the owner sees and can
 * correct the lines before they are added.
 */
fun spokenLines(spoken: String, now: LocalDateTime): String =
    spoken.split(AND).map { spokenLine(it, now) }.filter { it.isNotEmpty() }.joinToString("\n")

private val EXACT = Regex("^(?:\\d{4}-\\d{2}-\\d{2}|할\\s?일|알람|조건)\\s")

/** Typed text, read like speech line by line; lines already in the [addLines] format stay as they are. */
fun typedLines(text: String, now: LocalDateTime): String = text.lines().map { it.trim() }.filter { it.isNotEmpty() }
    .joinToString("\n") { if (EXACT.containsMatchIn(it)) it else spokenLine(it, now) }

private fun spokenLine(part: String, now: LocalDateTime): String {
    val text = part.trim().replace(REQUEST, "")
    REPEAT.find(text)?.let { repeat ->
        val rest = text.removeRange(repeat.range)
        val time = TIME.find(rest) ?: return tidy(text)
        val minute = minuteOf(time, guessAfternoon = false) ?: return tidy(text)
        val (word, days) = repeat.destructured
        val kind = when (word) {
            "" -> "매주 " + days.replace("요일", "").filter { it in WEEKDAYS_KO }
            "날마다" -> "매일"
            else -> word
        }
        return "$kind ${clock(minute)} " + nameOf(rest.removeRange(time.range))
    }
    WHEN_DONE.find(text)?.let {
        val (first, amount, unit, name) = it.destructured
        val minutes = if (amount.isEmpty()) 1 else number(amount) * if (unit == "시간") 60 else 1
        return "조건 ${tidy(first)} 완료 ${minutes}분뒤 ${nameOf(name)}"
    }
    IN_A_WHILE.find(text)?.let {
        val at = now.plusMinutes(number(it.groupValues[1]) * if (it.groupValues[2] == "시간") 60L else 1L)
        return "알람 ${at.toLocalDate()} ${clock(at.hour * 60 + at.minute)} 0분전 " + nameOf(text.removeRange(it.range))
    }
    val today = now.toLocalDate()
    val date = findDate(text, today)
    var rest = if (date == null) text else text.removeRange(date.first)
    val lead = LEAD.find(rest)
    if (lead != null) rest = rest.replaceRange(lead.range, " ")
    val time = TIME.find(rest)
    val minute = time?.let { minuteOf(it, guessAfternoon = true) }
    if (time == null || minute == null) {
        val name = tidy(date?.let { text.removeRange(it.first) } ?: text)
        return when {
            text.startsWith(SOMEDAY) || text.isBlank() -> tidy(text)
            name.isEmpty() -> "$today ${tidy(text)}"
            else -> "${date?.second ?: today} $name"
        }
    }
    val name = nameOf(rest.removeRange(time.range))
    val passed = minute <= now.hour * 60 + now.minute
    val day = date?.second ?: if (passed) today.plusDays(1) else today
    val before = lead?.let {
        val (h, m) = it.destructured
        (if (h.isEmpty()) 0 else number(h) * 60) + (m.toIntOrNull() ?: 0)
    } ?: defaultLead(name)
    return "알람 $day ${clock(minute)} " + (if (before > 0) "${before}분전 " else "") + name
}

private fun tidy(s: String) = s.trim().trim(',', '.').replace(Regex("\\s+"), " ").trim()

/** What is left once date and time are taken out; an alarm without a name is called "알람". */
private fun nameOf(s: String) = tidy(tidy(s).replace(ALARM_WORD, "")).ifEmpty { "알람" }

private fun number(s: String): Int = s.toIntOrNull() ?: (12 - HOURS.indexOf(s))

/**
 * Minute of the day; null when out of range. Without 오전/오후 the hour is taken as said, except that with
 * [guessAfternoon] (a single appointment) 1 to 5 mean the afternoon.
 */
private fun minuteOf(m: MatchResult, guessAfternoon: Boolean): Int? {
    val (part, h1, m1, h2, m2, half) = m.destructured
    val hour = number(h1.ifEmpty { h2 })
    val minute = if (half.isNotEmpty()) 30 else m1.ifEmpty { m2 }.ifEmpty { "0" }.toInt()
    val hour24 = when (part) {
        "오후", "저녁" -> if (hour < 12) hour + 12 else hour
        "밤" -> if (hour == 12) 0 else if (hour in 5..11) hour + 12 else hour
        "점심", "낮" -> if (hour in 1..5) hour + 12 else hour
        "오전", "아침", "새벽" -> if (hour == 12) 0 else hour
        else -> if (guessAfternoon && h1.isEmpty() && hour in 1..5) hour + 12 else hour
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
        val day = DayOfWeek.of(WEEKDAYS_KO.indexOf(it.groupValues[2]) + 1)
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
