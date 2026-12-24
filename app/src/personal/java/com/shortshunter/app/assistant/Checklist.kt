package com.shortshunter.app.assistant

import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZonedDateTime
import java.time.temporal.ChronoUnit

/** A daily item with an alarm at [minute] of the day. Done today when [doneDay] is today's epoch day. */
data class DailyItem(
    val id: String,
    val name: String,
    val minute: Int,
    val enabled: Boolean = true,
    val doneDay: Long = -1L,
) {
    fun isDone(day: LocalDate): Boolean = doneDay == day.toEpochDay()
}

/** A one-off to-do without an alarm; [due] is optional. */
data class Todo(val id: String, val text: String, val due: LocalDate?, val done: Boolean = false)

/** The whole checklist. [showBeforeShorts]: open it when a short-form session starts. */
data class Checklist(
    val items: List<DailyItem>,
    val todos: List<Todo> = emptyList(),
    val showBeforeShorts: Boolean = true,
) {
    /** Enabled items not done on [day], whatever their time. */
    fun remaining(day: LocalDate): List<DailyItem> =
        items.filter { it.enabled && !it.isDone(day) }.sortedBy { it.minute }

    /** Items whose alarm time has passed today and that are still unchecked: these keep the alarm ringing. */
    fun ringing(now: LocalDateTime): List<DailyItem> =
        remaining(now.toLocalDate()).filter { it.minute <= now.hour * 60 + now.minute }

    /** Open to-dos, earliest due date first, undated ones last. */
    fun openTodos(): List<Todo> = todos.filter { !it.done }.sortedWith(compareBy(nullsLast()) { it.due })

    /** Next alarm strictly after [now]: today unless the item is done or its time has passed, else tomorrow. */
    fun nextAlarm(now: ZonedDateTime): ZonedDateTime? = items.filter { it.enabled }.minOfOrNull { item ->
        val time = LocalTime.of(item.minute / 60, item.minute % 60)
        val today = now.toLocalDate().atTime(time).atZone(now.zone)
        if (today > now && !item.isDone(now.toLocalDate())) today
        else now.toLocalDate().plusDays(1).atTime(time).atZone(now.zone)
    }

    fun setItemDone(id: String, day: LocalDate, done: Boolean): Checklist =
        copy(items = items.map { if (it.id == id) it.copy(doneDay = if (done) day.toEpochDay() else -1L) else it })

    fun setTodoDone(id: String, done: Boolean): Checklist =
        copy(todos = todos.map { if (it.id == id) it.copy(done = done) else it })

    /** Adds [new], skipping ones whose text and date are already listed. */
    fun addTodos(new: List<Todo>): Checklist {
        val known = todos.map { it.text to it.due }.toSet()
        return copy(todos = todos + new.distinctBy { it.text to it.due }.filter { (it.text to it.due) !in known })
    }
}

/** Days from [today] to [due] (negative = overdue). */
fun daysLeft(due: LocalDate, today: LocalDate): Long = ChronoUnit.DAYS.between(today, due)

private val DATED_LINE = Regex("^(\\d{4}-\\d{2}-\\d{2})\\s+(.+)$")
private val SPACES = Regex("\\s+")

/** One to-do per line, optionally starting with a due date: `2026-12-31 text`. An impossible date stays text. */
fun parseTodos(text: String, newId: () -> String): List<Todo> = text.lines().mapNotNull { raw ->
    val line = raw.trim().replace(SPACES, " ")
    if (line.isEmpty()) return@mapNotNull null
    val match = DATED_LINE.find(line)
    val due = match?.let { runCatching { LocalDate.parse(it.groupValues[1]) }.getOrNull() }
    Todo(newId(), if (due != null) match.groupValues[2] else line, due)
}

// Stored format: one record per line, tab-separated, free text last. Texts never contain tabs or newlines.
private fun clean(s: String) = s.replace(SPACES, " ").trim()

internal fun encodeItems(items: List<DailyItem>): String =
    items.joinToString("\n") { "${it.id}\t${it.minute}\t${it.enabled}\t${it.doneDay}\t${clean(it.name)}" }

internal fun decodeItems(s: String): List<DailyItem> = s.lines().mapNotNull { line ->
    val f = line.split('\t', limit = 5)
    if (f.size < 5) return@mapNotNull null
    val minute = f[1].toIntOrNull()?.takeIf { it in 0..1439 } ?: return@mapNotNull null
    DailyItem(f[0], f[4], minute, f[2].toBoolean(), f[3].toLongOrNull() ?: -1L)
}

internal fun encodeTodos(todos: List<Todo>): String =
    todos.joinToString("\n") { "${it.id}\t${it.due ?: ""}\t${it.done}\t${clean(it.text)}" }

internal fun decodeTodos(s: String): List<Todo> = s.lines().mapNotNull { line ->
    val f = line.split('\t', limit = 4)
    if (f.size < 4) return@mapNotNull null
    Todo(f[0], f[3], runCatching { LocalDate.parse(f[1]) }.getOrNull(), f[2].toBoolean())
}
