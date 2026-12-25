package com.shortshunter.app.assistant

import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZonedDateTime
import java.time.temporal.ChronoUnit

/** Weekday set as bits, Monday = bit 0. */
const val EVERY_DAY = 0b1111111
const val WORKDAYS = 0b0011111
const val WEEKEND = 0b1100000

/** Start the alarm [delay] minutes after the item [itemId] was checked that day, instead of at a fixed time. */
data class After(val itemId: String, val delay: Int)

/**
 * How an alarm calls. [volume]: percent, 0 = not chosen yet, use the Shorts siren's volume; [pulses]: vibrations per
 * round; [tone]: content URI of a phone sound, null = the app's siren; [silenceMin]: minutes until an unanswered alarm
 * goes on as screen only, 0 = never.
 */
data class Call(
    val mode: AlarmMode = AlarmMode.SOUND_VIBRATE,
    val volume: Int = 0,
    val pulses: Int = 3,
    val tone: String? = null,
    val silenceMin: Int = 0,
)

/**
 * A repeating item with an alarm at [minute] of the day on the weekdays in [days], or, with [after], once another
 * item is done. Done today when [doneDay] is today's epoch day; [doneMinute] is when it was checked.
 *
 * [call]: its own alarm settings; null only until the store fills them in ([Checklist.withOwnCalls]).
 */
data class DailyItem(
    val id: String,
    val name: String,
    val minute: Int,
    val enabled: Boolean = true,
    val doneDay: Long = -1L,
    val doneMinute: Int = 0,
    val days: Int = EVERY_DAY,
    val after: After? = null,
    val call: Call? = null,
) {
    fun isDone(day: LocalDate): Boolean = doneDay == day.toEpochDay()

    /** Whether the item belongs to [day]'s checklist. */
    fun isOn(day: LocalDate): Boolean = enabled && days shr (day.dayOfWeek.value - 1) and 1 == 1
}

/**
 * A one-off to-do; [due] is optional. With [minute] (time of day on [due]) it has an alarm, [before] minutes ahead.
 */
data class Todo(
    val id: String,
    val text: String,
    val due: LocalDate?,
    val done: Boolean = false,
    val minute: Int? = null,
    val before: Int = 0,
) {
    val alarmAt: LocalDateTime?
        get() = if (due == null || minute == null) null else due.atTime(timeOf(minute)).minusMinutes(before.toLong())
}

/**
 * One entry the alarm is ringing for; [minute] is the time to show (for a to-do, the event's own time). [call] is null
 * for a to-do: it uses the common settings.
 */
data class Ringing(
    val id: String,
    val name: String,
    val minute: Int,
    val isTodo: Boolean,
    val call: Call? = null,
)

/** The whole checklist. [showBeforeShorts]: open it when a short-form session starts. */
data class Checklist(
    val items: List<DailyItem>,
    val todos: List<Todo> = emptyList(),
    val showBeforeShorts: Boolean = true,
) {
    /** The items of [day] not done yet, whatever their time. */
    fun remaining(day: LocalDate): List<DailyItem> =
        items.filter { it.isOn(day) && !it.isDone(day) }.sortedBy { it.minute }

    /** Alarm minute on [day]; null while the item it waits for is not done. Never past the end of the day. */
    fun alarmMinute(item: DailyItem, day: LocalDate): Int? {
        val after = item.after ?: return item.minute
        val first = items.firstOrNull { it.id == after.itemId && it.isDone(day) } ?: return null
        return (first.doneMinute + after.delay).coerceAtMost(LAST_MINUTE)
    }

    /**
     * What keeps the alarm ringing: today's items whose time has passed, and to-dos past their alarm until the end of
     * the due date.
     */
    fun ringing(now: LocalDateTime): List<Ringing> {
        val day = now.toLocalDate()
        val minute = now.hour * 60 + now.minute
        val daily = remaining(day).mapNotNull { item ->
            alarmMinute(item, day)?.takeIf { it <= minute }?.let { Ringing(item.id, item.name, it, isTodo = false, item.call) }
        }
        val once = openTodos().filter { t -> t.alarmAt?.let { it <= now } == true && day <= t.due }
        return daily + once.map { Ringing(it.id, it.text, it.minute ?: 0, isTodo = true) }
    }

    /**
     * True when the change from [previous] brought a to-do whose alarm time is already past but whose event is not,
     * e.g. "30 minutes before" added 20 minutes before: no alarm is ahead of it, so it has to ring now.
     */
    fun hasLateAlarm(previous: Checklist, now: LocalDateTime): Boolean {
        val before = previous.ringing(now).map { it.id }.toSet()
        val minute = now.hour * 60 + now.minute
        return ringing(now).any { r ->
            r.isTodo && r.id !in before && todos.first { it.id == r.id }.let { it.due != now.toLocalDate() || r.minute >= minute }
        }
    }

    /** Open to-dos, earliest first, undated ones last. */
    fun openTodos(): List<Todo> = todos.filter { !it.done }
        .sortedWith(compareBy<Todo, LocalDate?>(nullsLast()) { it.due }.thenBy(nullsLast()) { it.minute })

    /** Next alarm strictly after [now]. An item already done today rings on its next day. */
    fun nextAlarm(now: ZonedDateTime): ZonedDateTime? {
        val today = now.toLocalDate()
        val daily = items.filter { it.enabled }.mapNotNull { item ->
            (0L..7L).firstNotNullOfOrNull { ahead ->
                val day = today.plusDays(ahead)
                if (!item.isOn(day) || item.isDone(day)) return@firstNotNullOfOrNull null
                alarmMinute(item, day)?.let { day.atTime(timeOf(it)).atZone(now.zone) }?.takeIf { it > now }
            }
        }
        val once = openTodos().mapNotNull { it.alarmAt?.atZone(now.zone)?.takeIf { at -> at > now } }
        return (daily + once).minOrNull()
    }

    fun setItemDone(id: String, now: LocalDateTime, done: Boolean): Checklist = copy(
        items = items.map {
            if (it.id != id) it
            else if (done) it.copy(doneDay = now.toLocalDate().toEpochDay(), doneMinute = now.hour * 60 + now.minute)
            else it.copy(doneDay = -1L)
        },
    )

    fun setTodoDone(id: String, done: Boolean): Checklist =
        copy(todos = todos.map { if (it.id == id) it.copy(done = done) else it })

    fun check(ringing: Ringing, now: LocalDateTime): Checklist =
        if (ringing.isTodo) setTodoDone(ringing.id, true) else setItemDone(ringing.id, now, true)

    /** Gives items without alarm settings the [common] ones as a start; later changes to those no longer reach them. */
    fun withOwnCalls(common: Call): Checklist = copy(items = items.map { if (it.call == null) it.copy(call = common) else it })

    /** Stores an edited item. Moved to a later time today, it rings again even if it was checked already. */
    fun editItem(edited: DailyItem, now: LocalDateTime): Checklist = copy(
        items = items.map { old ->
            if (old.id != edited.id) return@map old
            val later = edited.minute != old.minute && edited.minute > now.hour * 60 + now.minute
            edited.copy(name = edited.name.trim(), doneDay = if (later) -1L else old.doneDay, doneMinute = old.doneMinute)
        },
    )

    /** Removes the item; items that waited for it get their fixed time back. */
    fun removeItem(id: String): Checklist =
        copy(items = items.filter { it.id != id }.map { if (it.after?.itemId == id) it.copy(after = null) else it })

    /** Adds [new], skipping ones already listed. */
    fun addTodos(new: List<Todo>): Checklist {
        fun key(t: Todo) = listOf(t.text, t.due, t.minute, t.before)
        val known = todos.map(::key).toSet()
        return copy(todos = todos + new.distinctBy(::key).filter { key(it) !in known })
    }
}

internal const val LAST_MINUTE = 24 * 60 - 1

private fun timeOf(minute: Int): LocalTime = LocalTime.of(minute / 60, minute % 60)

/** Days from [today] to [due] (negative = overdue). */
fun daysLeft(due: LocalDate, today: LocalDate): Long = ChronoUnit.DAYS.between(today, due)

private val DATED_LINE = Regex("^(\\d{4}-\\d{2}-\\d{2})\\s+(?:(\\d{1,2}):(\\d{2})\\s+)?(.+)$")
private val LEAD = Regex("(?:^|\\s)(\\d{1,3})\\s*(분|시간)\\s*전(?:에)?(?=\\s|$)")
private val TRAVEL = Regex("기차|열차|KTX|SRT|ITX|버스|비행기|항공", RegexOption.IGNORE_CASE)
private val SPACES = Regex("\\s+")

/** Minutes ahead when none are given: leaving for a train at its departure time is too late. */
internal fun defaultLead(text: String): Int = if (TRAVEL.containsMatchIn(text)) 30 else 0

/**
 * One to-do per line, optionally starting with a due date, or a date and time for an alarm: `2026-12-31 text`,
 * `2026-12-28 14:30 30분전 기차`. An impossible date stays text.
 */
fun parseTodos(text: String, newId: () -> String): List<Todo> = text.lines().mapNotNull { raw ->
    val line = raw.trim().replace(SPACES, " ")
    if (line.isEmpty()) return@mapNotNull null
    val match = DATED_LINE.find(line)
    val due = match?.let { runCatching { LocalDate.parse(it.groupValues[1]) }.getOrNull() }
        ?: return@mapNotNull Todo(newId(), line, null)
    val (_, h, m, rest) = match.destructured
    if (h.isEmpty()) return@mapNotNull Todo(newId(), rest, due)
    if (h.toInt() > 23 || m.toInt() > 59) return@mapNotNull Todo(newId(), "$h:$m $rest", due)
    val lead = LEAD.find(rest)
    val name = (if (lead == null) rest else rest.removeRange(lead.range)).trim().ifEmpty { rest }
    val before = lead?.let { it.groupValues[1].toInt() * if (it.groupValues[2] == "시간") 60 else 1 } ?: defaultLead(rest)
    Todo(newId(), name, due, minute = h.toInt() * 60 + m.toInt(), before = before)
}

// Stored format: one record per line, tab-separated, free text last. Texts never contain tabs or newlines.
private fun clean(s: String) = s.replace(SPACES, " ").trim()

internal fun encodeItems(items: List<DailyItem>): String = items.joinToString("\n") {
    listOf(
        it.id, it.minute, it.enabled, it.doneDay, it.doneMinute, it.days,
        it.after?.itemId.orEmpty(), it.after?.delay ?: 0,
        it.call?.mode?.name.orEmpty(), it.call?.pulses ?: 0, it.call?.tone.orEmpty(),
        it.call?.volume ?: 0, it.call?.silenceMin ?: 0, clean(it.name),
    ).joinToString("\t")
}

/**
 * Reads the current 14 fields and those of older versions: 12 (1.6.0, where an unset mode, count or sound meant the
 * common one), 9 (1.5.0) and 5. What is not stored is taken from [common].
 */
internal fun decodeItems(s: String, common: Call): List<DailyItem> = s.lines().mapNotNull { line ->
    val f = line.split('\t')
    if (f.size !in setOf(5, 9, 12, 14)) return@mapNotNull null
    val minute = f[1].toIntOrNull()?.takeIf { it in 0..LAST_MINUTE } ?: return@mapNotNull null
    val item = DailyItem(f[0], f.last(), minute, f[2].toBoolean(), f[3].toLongOrNull() ?: -1L, call = common)
    if (f.size == 5) return@mapNotNull item
    val timed = item.copy(
        doneMinute = f[4].toIntOrNull() ?: 0,
        days = f[5].toIntOrNull() ?: EVERY_DAY,
        after = if (f[6].isEmpty()) null else After(f[6], f[7].toIntOrNull() ?: 0),
    )
    if (f.size == 9) return@mapNotNull timed
    val mode = AlarmMode.entries.firstOrNull { it.name == f[8] }
    if (f.size == 14 && mode == null) return@mapNotNull timed
    timed.copy(
        call = Call(
            mode = mode ?: common.mode,
            volume = if (f.size == 14) f[11].toIntOrNull() ?: 0 else common.volume,
            pulses = f[9].toIntOrNull()?.takeIf { it > 0 } ?: common.pulses,
            tone = f[10].ifEmpty { if (f.size == 14) null else common.tone },
            silenceMin = if (f.size == 14) f[12].toIntOrNull() ?: 0 else common.silenceMin,
        ),
    )
}

internal fun encodeTodos(todos: List<Todo>): String = todos.joinToString("\n") {
    listOf(it.id, it.due ?: "", it.done, it.minute ?: "", it.before, clean(it.text)).joinToString("\t")
}

/**
 * Reads the current six fields and the four of version 1.4.0 and older. That version kept a time given for a dated
 * to-do in its text; reading it like a new line turns it into an alarm.
 */
internal fun decodeTodos(s: String): List<Todo> = s.lines().mapNotNull { line ->
    val f = line.split('\t')
    val due = f.getOrNull(1)?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
    val done = f.getOrNull(2).toBoolean()
    when (f.size) {
        4 -> if (due == null) Todo(f[0], f[3], null, done) else parseTodos("$due ${f[3]}") { f[0] }.single().copy(done = done)
        6 -> Todo(f[0], f[5], due, done, f[3].toIntOrNull(), f[4].toIntOrNull() ?: 0)
        else -> null
    }
}
