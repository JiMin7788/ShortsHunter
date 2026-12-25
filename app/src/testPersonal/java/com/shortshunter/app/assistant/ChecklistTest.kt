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
        assertEquals(at(18, 30), list.setItemDone("w", day.atTime(9, 0), true).nextAlarm(at(9, 0)))
        assertEquals(at(17, 30).plusDays(1), list.nextAlarm(at(19, 0)))
        assertNull(list.copy(items = list.items.map { it.copy(enabled = false) }).nextAlarm(at(9, 0)))
    }

    @Test
    fun ringsUntilEveryPassedItemIsChecked() {
        assertEquals(emptyList<String>(), ringing(list, day.atTime(17, 29)))
        assertEquals(listOf("w"), ringing(list, day.atTime(17, 30)))
        assertEquals(listOf("w", "r"), ringing(list, day.atTime(18, 45)))
        assertEquals(listOf("r"), ringing(list.setItemDone("w", day.atTime(9, 0), true), day.atTime(18, 45)))
    }

    @Test
    fun checksCountForOneDayOnly() {
        val done = list.setItemDone("w", day.atTime(9, 0), true)
        assertEquals(listOf("r", "s"), done.remaining(day).map { it.id })
        assertEquals(listOf("w", "r", "s"), done.remaining(day.plusDays(1)).map { it.id })
        assertEquals(3, done.setItemDone("w", day.atTime(9, 0), false).remaining(day).size)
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
    fun weekdaysAndConditions() {
        val monday = LocalDate.of(2026, 12, 28)
        val l = Checklist(
            listOf(
                DailyItem("w", "운동", 1050, days = WORKDAYS),
                DailyItem("r", "보충", 1110, after = After("w", 30)),
            ),
        )
        val saturday = day.plusDays(1).atTime(9, 0)
        assertEquals(monday.atTime(17, 30).atZone(zone), l.nextAlarm(saturday.atZone(zone)))
        assertEquals(listOf("r"), l.remaining(saturday.toLocalDate()).map { it.id })
        assertEquals(emptyList<String>(), ringing(l, saturday.withHour(23))) // 보충 waits for 운동
        val done = l.setItemDone("w", monday.atTime(18, 0), true)
        assertEquals(monday.atTime(18, 30).atZone(zone), done.nextAlarm(monday.atTime(18, 0).atZone(zone)))
        assertEquals(emptyList<String>(), ringing(done, monday.atTime(18, 29)))
        assertEquals(listOf("r"), ringing(done, monday.atTime(18, 30)))
        assertEquals(DailyItem("r", "보충", 1110), l.removeItem("w").items.single())
        assertNull(l.copy(items = l.items.drop(1)).nextAlarm(saturday.atZone(zone)))
    }

    @Test
    fun timedTodoRingsAheadUntilItsDayEnds() {
        val t = parseTodos("2026-12-26 15:26 1시간 전 기차") { "t" }.single()
        assertEquals(Todo("t", "기차", day.plusDays(1), minute = 926, before = 60), t)
        val l = Checklist(emptyList(), listOf(t))
        assertEquals(at(14, 26).plusDays(1), l.nextAlarm(at(9, 0)))
        assertEquals(emptyList<String>(), ringing(l, day.plusDays(1).atTime(14, 25)))
        assertEquals(listOf(Ringing("t", "기차", 926, true)), l.ringing(day.plusDays(1).atTime(14, 26)))
        assertEquals(emptyList<String>(), ringing(l, day.plusDays(2).atTime(0, 0)))
        assertEquals(emptyList<Todo>(), l.check(l.ringing(day.plusDays(1).atTime(15, 0)).single(), day.atTime(1, 0)).openTodos())
        assertEquals(0, parseTodos("2026-12-26 15:26 회의") { "t" }.single().before)
        assertEquals("25:00 회의", parseTodos("2026-12-26 25:00 회의") { "t" }.single().text)
    }

    @Test
    fun alarmAddedAfterItsLeadTimeIsLate() {
        val train = Checklist(emptyList(), parseTodos("2026-12-25 15:26 30분전 기차") { "t" })
        val none = Checklist(emptyList())
        assertEquals(false, train.hasLateAlarm(none, day.atTime(14, 55)))
        assertEquals(true, train.hasLateAlarm(none, day.atTime(15, 10)))
        assertEquals(false, train.hasLateAlarm(train, day.atTime(15, 10)))
        assertEquals(false, train.hasLateAlarm(none, day.atTime(15, 27)))
    }

    @Test
    fun editingToALaterTimeRingsAgainToday() {
        val done = list.setItemDone("w", day.atTime(9, 0), true)
        val item = done.items.first { it.id == "w" }
        fun edited(change: DailyItem) = done.editItem(change, day.atTime(10, 0)).items.first { it.id == "w" }
        assertEquals(false, edited(item.copy(minute = 1200)).isDone(day))
        assertEquals(true, edited(item.copy(minute = 300)).isDone(day))
        assertEquals("달리기", edited(item.copy(name = " 달리기 ")).name)
        assertEquals(true, edited(item.copy(name = "달리기")).isDone(day))
    }

    @Test
    fun trainsSavedByTheOldVersionBecomeAlarms() {
        val old = "a\t2026-12-25\tfalse\t15:26 조치원행 기차 탑승\nb\t\tfalse\t23시 수면\nc\t2026-12-28\ttrue\t강의평가"
        assertEquals(
            listOf(
                Todo("a", "조치원행 기차 탑승", day, minute = 926, before = 30),
                Todo("b", "23시 수면", null),
                Todo("c", "강의평가", LocalDate.of(2026, 12, 28), done = true),
            ),
            decodeTodos(old),
        )
        assertEquals(DailyItem("w", "운동", 1050, false, 5L, call = Call()), decodeItems("w\t1050\tfalse\t5\t운동", Call()).single())
        assertEquals(DailyItem("w", "운동", 1050, true, 5L, 7, 3, After("a", 9), Call()), decodeItems("w\t1050\ttrue\t5\t7\t3\ta\t9\t운동", Call()).single())
    }

    @Test
    fun repeatingAlarmsKeepTheirOwnSettings() {
        val common = Call(AlarmMode.VIBRATE, 40, 5, "content://x/1", 10)
        val own = Call(AlarmMode.SOUND, 80)
        val l = Checklist(listOf(DailyItem("a", "x", 0), DailyItem("b", "y", 0, call = own)), parseTodos("2026-12-25 00:00 z") { "t" })
        val filled = l.withOwnCalls(common)
        assertEquals(listOf(common, own), filled.items.map { it.call })
        assertEquals(filled, filled.withOwnCalls(Call()))
        assertEquals(listOf(common, own, null), filled.ringing(day.atTime(1, 0)).map { it.call })
        // 1.6.0: an unset mode, count or sound meant the common one.
        val old = "a\t5\ttrue\t-1\t0\t127\t\t0\tSOUND\t0\t\tx\nb\t5\ttrue\t-1\t0\t127\t\t0\t\t7\tcontent://x/2\ty"
        assertEquals(
            listOf(common.copy(mode = AlarmMode.SOUND), common.copy(pulses = 7, tone = "content://x/2")),
            decodeItems(old, common).map { it.call },
        )
    }

    @Test
    fun storedFormatRoundTrips() {
        val items = list.setItemDone("w", day.atTime(9, 5), true).items +
            DailyItem("c", "x", 5, days = WEEKEND, after = After("w", 30), call = Call(AlarmMode.VIBRATE, 70, 5, "content://x/1", 15)) +
            DailyItem("d", "y", 6, call = Call())
        val common = Call(AlarmMode.SCREEN, tone = "content://x/9")
        assertEquals(Checklist(items).withOwnCalls(common).items, decodeItems(encodeItems(items), common))
        val todos = listOf(Todo("1", "a: b, \"c\"", day, true), Todo("2", "d", null), Todo("3", "e", day, minute = 0, before = 30))
        assertEquals(todos, decodeTodos(encodeTodos(todos)))
        assertEquals(emptyList<Todo>(), decodeTodos(""))
        assertEquals(emptyList<DailyItem>(), decodeItems("x\t9999\ttrue\t-1\tbad", Call()))
    }
}
