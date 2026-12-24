package com.shortshunter.app.assistant

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZonedDateTime

class ChecklistTest {
    private val zone = ZoneId.of("Asia/Seoul")
    private val day = LocalDate.of(2026, 12, 25)
    private val list = Checklist(
        listOf(DailyItem("s", "영양제", 1140), DailyItem("w", "운동", 1050), DailyItem("r", "보충", 1110)),
    )

    private fun at(h: Int, m: Int): ZonedDateTime = day.atTime(h, m).atZone(zone)
    private fun ringing(l: Checklist, t: LocalDateTime) = l.ringing(t).map { it.id }

    @Test
    fun nextAlarmIsTheNextUncheckedTime() {
        assertEquals(at(17, 30), list.nextAlarm(at(9, 0)))
        assertEquals(at(18, 30), list.nextAlarm(at(17, 30))) // strictly after now
        assertEquals(at(18, 30), list.setItemDone("w", day, true).nextAlarm(at(9, 0)))
        assertEquals(at(17, 30).plusDays(1), list.nextAlarm(at(19, 0)))
        assertNull(list.copy(items = list.items.map { it.copy(enabled = false) }).nextAlarm(at(9, 0)))
    }

    @Test
    fun ringsUntilEveryPassedItemIsChecked() {
        assertEquals(emptyList<String>(), ringing(list, day.atTime(17, 29)))
        assertEquals(listOf("w"), ringing(list, day.atTime(17, 30)))
        assertEquals(listOf("w", "r"), ringing(list, day.atTime(18, 45)))
        assertEquals(listOf("r"), ringing(list.setItemDone("w", day, true), day.atTime(18, 45)))
    }

    @Test
    fun checksCountForOneDayOnly() {
        val done = list.setItemDone("w", day, true)
        assertEquals(listOf("r", "s"), done.remaining(day).map { it.id })
        assertEquals(listOf("w", "r", "s"), done.remaining(day.plusDays(1)).map { it.id })
        assertEquals(3, done.setItemDone("w", day, false).remaining(day).size)
    }

    @Test
    fun todosAreParsedSortedAndNotDuplicated() {
        var n = 0
        val text = "문의하기\n\n 2026-12-31  카드 쓰기 \n2026-12-28 강의평가\n2026-02-31 이상한 날짜"
        val parsed = parseTodos(text) { "${n++}" }
        assertEquals(listOf("문의하기", "카드 쓰기", "강의평가", "2026-02-31 이상한 날짜"), parsed.map { it.text })
        val l = list.addTodos(parsed).addTodos(parsed)
        assertEquals(listOf("강의평가", "카드 쓰기", "문의하기", "2026-02-31 이상한 날짜"), l.openTodos().map { it.text })
        assertEquals(3, l.setTodoDone(parsed[0].id, true).openTodos().size)
        assertEquals(3L, daysLeft(parsed[2].due!!, day))
    }

    @Test
    fun storedFormatRoundTrips() {
        val items = list.setItemDone("w", day, true).items
        assertEquals(items, decodeItems(encodeItems(items)))
        val todos = listOf(Todo("1", "a: b, \"c\"", day, true), Todo("2", "d", null))
        assertEquals(todos, decodeTodos(encodeTodos(todos)))
        assertEquals(emptyList<Todo>(), decodeTodos(""))
        assertEquals(emptyList<DailyItem>(), decodeItems("x\t9999\ttrue\t-1\tbad"))
    }
}
