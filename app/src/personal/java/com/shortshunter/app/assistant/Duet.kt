package com.shortshunter.app.assistant

import java.time.LocalDate

/** A Gmail draft written for the app by Claude (Duet): its message [id] and plain-text body. */
data class DuetDraft(val id: String, val text: String)

/** What adding lines did: the new checklist and the names of what was added or changed. */
data class Added(val list: Checklist, val names: List<String>)

private const val MAX_LINES = 50
private const val MAX_NAME = 100
private val BULLET = Regex("^[-*•·]\\s*")
private val DAILY = Regex("^매일\\s+(\\d{1,2}):(\\d{2})\\s+(.+)$")
private val TODO = Regex("^할\\s?일\\s*:?\\s+(.+)$")

/**
 * Adds one entry per line. `매일 07:00 name` is a daily item with an alarm; one with the same name gets the new time
 * instead. `할일 [2026-12-31] text` is a to-do. Any other line is a to-do as well, except when [keywordsOnly] (text
 * written by Duet, which may carry greetings or a signature): then it is skipped unless it starts with `매일`.
 */
fun addLines(list: Checklist, text: String, keywordsOnly: Boolean, newId: () -> String): Added {
    var result = list
    val names = mutableListOf<String>()
    for (raw in text.lines().map { it.trim().replace(BULLET, "") }.filter { it.isNotEmpty() }.take(MAX_LINES)) {
        val daily = DAILY.find(raw)
        val hour = daily?.groupValues?.get(1)?.toInt() ?: -1
        val minute = daily?.groupValues?.get(2)?.toInt() ?: -1
        if (daily != null && hour in 0..23 && minute in 0..59) {
            val name = daily.groupValues[3].trim().take(MAX_NAME)
            val at = hour * 60 + minute
            val old = result.items.firstOrNull { it.name == name }
            if (old != null && old.minute == at && old.enabled) continue
            val items = if (old == null) {
                result.items + DailyItem(newId(), name, at)
            } else {
                result.items.map { if (it.id == old.id) it.copy(minute = at, enabled = true) else it }
            }
            result = result.copy(items = items)
            names += name
            continue
        }
        val keyword = TODO.find(raw)
        if (keywordsOnly && keyword == null && !raw.startsWith("매일")) continue
        val todos = parseTodos(keyword?.groupValues?.get(1) ?: raw, newId).map { it.copy(text = it.text.take(MAX_NAME)) }
        val next = result.addTodos(todos)
        if (next.todos.size > result.todos.size) names += todos.map { it.text }
        result = next
    }
    return Added(result, names)
}

/** Whether a draft has at least one line for the app; others are left alone in the mailbox. */
fun isForApp(draft: DuetDraft): Boolean =
    draft.text.lines().map { it.trim().replace(BULLET, "") }.any { TODO.containsMatchIn(it) || it.startsWith("매일") }

/** The checklist as text for Duet to read (kept as one mail in the owner's mailbox). */
fun statusText(list: Checklist, today: LocalDate): String = buildString {
    fun mark(done: Boolean) = if (done) "[완료]" else "[미완료]"
    append("$today\n\n매일 체크리스트\n")
    list.items.sortedBy { it.minute }.forEach {
        val time = "%02d:%02d".format(java.util.Locale.ROOT, it.minute / 60, it.minute % 60)
        append("${if (it.enabled) mark(it.isDone(today)) else "[꺼짐]"} $time ${it.name}\n")
    }
    append("\n할 일\n")
    (list.openTodos() + list.todos.filter { it.done }).forEach {
        append("${mark(it.done)} ${it.due?.let { d -> "$d " } ?: ""}${it.text}\n")
    }
}

/** Request body of one sync: message ids already added (their drafts are deleted) and the current status. */
internal fun syncPayload(token: String, done: Set<String>, status: String): String =
    "{\"token\":${jsonString(token)},\"action\":\"sync\"," +
        "\"done\":[${done.joinToString(",") { jsonString(it) }}],\"status\":${jsonString(status)}}"
