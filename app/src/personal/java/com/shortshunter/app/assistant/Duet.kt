package com.shortshunter.app.assistant

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.format.TextStyle
import java.util.Locale

/** A Gmail draft written for the app by Claude (Duet): its message [id] and plain-text body. */
data class DuetDraft(val id: String, val text: String)

/** What adding lines did: the new checklist and the names of what was added or changed. */
data class Added(val list: Checklist, val names: List<String>)

private const val MAX_LINES = 50
private const val MAX_NAME = 100
internal const val WEEKDAYS_KO = "월화수목금토일"
private val BULLET = Regex("^[-*•·]\\s*")
private val REPEAT = Regex("^(매일|평일|주말|매주\\s+([$WEEKDAYS_KO]+))\\s+(\\d{1,2}):(\\d{2})\\s+(.+)$")
private val CONDITION = Regex("^조건\\s+(.+?)\\s+완료\\s+(\\d{1,3})\\s*(분|시간)\\s*(?:뒤|후)\\s+(.+)$")
private val ONCE = Regex("^(?:할\\s?일|알람)\\s*:?\\s+(.+)$")
private val KEYWORD = Regex("^(?:할\\s?일|알람|매일|평일|주말|매주|조건)\\s*:?\\s")

private fun entries(text: String) = text.lines().map { it.trim().replace(BULLET, "") }.filter { it.isNotEmpty() }

/**
 * Adds one entry per line:
 * - `매일 07:00 name`, `평일 …`, `주말 …`, `매주 월수금 07:00 name`: repeating item with an alarm;
 * - `조건 운동 완료 30분뒤 name`: item whose alarm starts after another one is checked;
 * - `알람 2026-12-28 14:30 30분전 name`: one alarm; `할일 [2026-12-31] text`: a to-do. Both words mean the same.
 *
 * A to-do without a date is for today; with a time that has passed, for tomorrow. `언젠가 text` has no date.
 *
 * A repeating item with the same name is changed instead of added. A line that cannot be read becomes a to-do, so
 * nothing is lost, except when [keywordsOnly] (text written by Duet, which may carry greetings or a signature): then
 * lines without a keyword are skipped.
 */
fun addLines(list: Checklist, text: String, now: LocalDateTime, keywordsOnly: Boolean, newId: () -> String): Added {
    var result = list
    val names = mutableListOf<String>()
    for (raw in entries(text).take(MAX_LINES)) {
        val item = repeating(raw, newId) ?: conditional(raw, result, newId)
        if (item != null) {
            val old = result.items.firstOrNull { it.name == item.name }
            val new = old?.copy(minute = item.minute, days = item.days, after = item.after, enabled = true) ?: item
            if (new == old) continue
            result = result.copy(items = if (old == null) result.items + new else result.items.map { if (it.id == old.id) new else it })
            names += new.name
            continue
        }
        if (keywordsOnly && !KEYWORD.containsMatchIn(raw)) continue
        val todos = parseTodos(dated(ONCE.find(raw)?.groupValues?.get(1) ?: raw, now), newId)
            .map { it.copy(text = it.text.take(MAX_NAME)) }
        val next = result.addTodos(todos)
        if (next.todos.size > result.todos.size) names += todos.map { it.text }
        result = next
    }
    return Added(result, names)
}

private val STARTS_WITH_DATE = Regex("^\\d{4}-\\d{2}-\\d{2}\\s")
private val STARTS_WITH_TIME = Regex("^(\\d{1,2}):(\\d{2})\\s")
internal const val SOMEDAY = "언젠가 "

/** [entry] with the date it is meant for in front. */
private fun dated(entry: String, now: LocalDateTime): String {
    if (entry.startsWith(SOMEDAY)) return entry.removePrefix(SOMEDAY)
    if (STARTS_WITH_DATE.containsMatchIn(entry)) return entry
    val time = STARTS_WITH_TIME.find(entry)?.let { it.groupValues[1].toInt() * 60 + it.groupValues[2].toInt() }
    val passed = time != null && time <= now.hour * 60 + now.minute
    return "${now.toLocalDate().plusDays(if (passed) 1 else 0)} $entry"
}

private fun repeating(line: String, newId: () -> String): DailyItem? {
    val (kind, letters, h, m, name) = REPEAT.find(line)?.destructured ?: return null
    if (h.toInt() > 23 || m.toInt() > 59) return null
    val days = when (kind) {
        "매일" -> EVERY_DAY
        "평일" -> WORKDAYS
        "주말" -> WEEKEND
        else -> letters.fold(0) { bits, c -> bits or (1 shl WEEKDAYS_KO.indexOf(c)) }
    }
    return DailyItem(newId(), name.trim().take(MAX_NAME), h.toInt() * 60 + m.toInt(), days = days)
}

/** The item waited for is found by its exact name, or by part of it when only one fits. */
private fun conditional(line: String, list: Checklist, newId: () -> String): DailyItem? {
    val (first, amount, unit, name) = CONDITION.find(line)?.destructured ?: return null
    val others = list.items.filter { it.name != name }
    val before = others.firstOrNull { it.name == first }
        ?: others.singleOrNull { first in it.name || it.name in first }
        ?: return null
    // At least a minute: the alarm has to lie after the moment of checking.
    val delay = (amount.toInt() * if (unit == "시간") 60 else 1).coerceAtLeast(1)
    val fixed = (before.minute + delay).coerceAtMost(LAST_MINUTE)
    return DailyItem(newId(), name.trim().take(MAX_NAME), fixed, days = before.days, after = After(before.id, delay))
}

/** Whether a draft has at least one line for the app; others are left alone in the mailbox. */
fun isForApp(draft: DuetDraft): Boolean = entries(draft.text).any { KEYWORD.containsMatchIn(it) }

/** `HH:mm` for the line format (the same in every language). */
internal fun clock(minute: Int): String = "%02d:%02d".format(Locale.ROOT, minute / 60, minute % 60)

/** Short weekday names of [days] in week order, e.g. "월 수 금". */
fun weekdayNames(days: Int, locale: Locale): String = DayOfWeek.entries.filter { days shr (it.value - 1) and 1 == 1 }
    .joinToString(" ") { it.getDisplayName(TextStyle.SHORT, locale) }

/** The checklist as text for Duet to read (kept as one mail in the owner's mailbox). */
fun statusText(list: Checklist, today: LocalDate): String = buildString {
    fun mark(done: Boolean) = if (done) "[완료]" else "[미완료]"
    append("$today\n\n반복 체크리스트\n")
    list.items.sortedBy { it.minute }.forEach { item ->
        val state = if (!item.enabled) "[꺼짐]" else if (!item.isOn(today)) "[오늘 아님]" else mark(item.isDone(today))
        val first = item.after?.let { a -> list.items.firstOrNull { it.id == a.itemId } }
        val time = if (first != null) "${first.name} 완료 ${item.after.delay}분 뒤" else clock(item.minute)
        val days = if (item.days == EVERY_DAY) "" else "(${weekdayNames(item.days, Locale.KOREAN)}) "
        append("$state $days$time ${item.name}\n")
    }
    append("\n할 일과 한 번 알람\n")
    (list.openTodos() + list.todos.filter { it.done }).forEach {
        val time = it.minute?.let { m -> "${clock(m)} (알람 ${it.before}분 전) " }.orEmpty()
        append("${mark(it.done)} ${it.due?.let { d -> "$d " } ?: ""}$time${it.text}\n")
    }
}

/** Request body of one sync: message ids already added (their drafts are deleted) and the current status. */
internal fun syncPayload(token: String, done: Set<String>, status: String): String =
    "{\"token\":${jsonString(token)},\"action\":\"sync\"," +
        "\"done\":[${done.joinToString(",") { jsonString(it) }}],\"status\":${jsonString(status)}}"
