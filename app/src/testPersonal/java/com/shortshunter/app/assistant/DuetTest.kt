package com.shortshunter.app.assistant

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class DuetTest {
    private val day = LocalDate.of(2026, 12, 25)
    private val base = Checklist(listOf(DailyItem("w", "운동", 1050)))
    private var n = 0
    private fun add(text: String, list: Checklist = base, keywordsOnly: Boolean = true) =
        addLines(list, text, day.atTime(10, 0), keywordsOnly) { "n${n++}" }

    @Test
    fun keywordLinesBecomeItemsAndTodos() {
        val r = add("안녕하세요\n- 할일 2026-12-28 강의평가\n할 일: 문의하기\n매일 7:05 물 마시기\n감사합니다")
        assertEquals(listOf("강의평가", "문의하기", "물 마시기"), r.names)
        assertEquals(listOf("강의평가" to LocalDate.of(2026, 12, 28), "문의하기" to day), r.list.todos.map { it.text to it.due })
        assertEquals("물 마시기" to 425, r.list.items.last().let { it.name to it.minute })
    }

    @Test
    fun sameNameMovesTheTimeAndRepeatsChangeNothing() {
        val r = add("매일 18:00 운동", base.copy(items = base.items.map { it.copy(enabled = false) }))
        assertEquals(listOf(DailyItem("w", "운동", 1080)), r.list.items)
        assertEquals(Added(r.list, emptyList()), add("매일 18:00 운동", r.list))
        val t = add("할일 a").list
        assertEquals(Added(t, emptyList()), add("할일 a", t))
    }

    @Test
    fun dailyWithoutAUsableTimeIsKeptAsATodo() {
        assertEquals(listOf("매일 25:00 잠", "매일 스트레칭"), add("매일 25:00 잠\n매일 스트레칭").list.todos.map { it.text })
    }

    @Test
    fun typedLinesNeedNoKeyword() {
        val r = add("2026-12-31 카드 쓰기\n매일 08:00 약", keywordsOnly = false)
        assertEquals(listOf("카드 쓰기", "약"), r.names)
    }

    @Test
    fun draftsWithoutKeywordsAreNotOurs() {
        assertTrue(isForApp(DuetDraft("1", "hi\n* 할일 a")))
        assertFalse(isForApp(DuetDraft("1", "오늘 할일이 많다\n안녕")))
    }

    @Test
    fun withoutADateItIsForToday() {
        val r = add("할일 우유\n알람 23:00 수면\n알람 08:00 약\n할일 언젠가 여행 계획").list.todos
        assertEquals(listOf(day, day, day.plusDays(1), null), r.map { it.due })
        assertEquals(listOf(null, 1380, 480, null), r.map { it.minute })
        assertEquals("여행 계획", r.last().text)
    }

    @Test
    fun alarmLines() {
        val r = add("알람 2026-12-25 15:26 조치원행 기차\n할일 2026-12-25 17:47 10분전 기차\n평일 07:00 기상\n매주 월수금 08:00 영어")
        assertEquals(listOf(926 to 30, 1067 to 10), r.list.todos.map { it.minute to it.before })
        assertEquals(listOf(EVERY_DAY, WORKDAYS, 0b10101), r.list.items.map { it.days })
    }

    @Test
    fun conditionLineWaitsForTheNamedItem() {
        val r = add("조건 운동 완료 30분뒤 보충 먹기")
        assertEquals(DailyItem("n0", "보충 먹기", 1080, after = After("w", 30)), r.list.items.last())
        assertEquals("조건 수영 완료 30분뒤 샤워", add("조건 수영 완료 30분뒤 샤워").list.todos.single().text)
    }

    @Test
    fun statusListsEverything() {
        val list = Checklist(
            listOf(
                DailyItem("w", "운동", 1050, doneDay = day.toEpochDay()),
                DailyItem("x", "약", 480, enabled = false),
                DailyItem("y", "늦잠", 600, days = WEEKEND),
                DailyItem("z", "보충", 1110, after = After("w", 30)),
            ),
            listOf(Todo("1", "b", null, done = true), Todo("2", "a", day), Todo("3", "기차", day, minute = 926, before = 30)),
        )
        assertEquals(
            "2026-12-25\n\n반복 체크리스트\n[꺼짐] 08:00 약\n[오늘 아님] (토 일) 10:00 늦잠\n[완료] 17:30 운동\n" +
                "[미완료] 운동 완료 30분 뒤 보충\n\n할 일과 한 번 알람\n[미완료] 2026-12-25 15:26 (알람 30분 전) 기차\n" +
                "[미완료] 2026-12-25 a\n[완료] b\n",
            statusText(list, day),
        )
    }

    @Test
    fun payloadIsJson() {
        assertEquals("""{"token":"t","action":"sync","done":["a","b"],"status":"x\ny"}""", syncPayload("t", setOf("a", "b"), "x\ny"))
    }
}
