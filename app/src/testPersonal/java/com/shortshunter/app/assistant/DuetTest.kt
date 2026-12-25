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
        addLines(list, text, keywordsOnly) { "n${n++}" }

    @Test
    fun keywordLinesBecomeItemsAndTodos() {
        val r = add("안녕하세요\n- 할일 2026-12-28 강의평가\n할 일: 문의하기\n매일 7:05 물 마시기\n감사합니다")
        assertEquals(listOf("강의평가", "문의하기", "물 마시기"), r.names)
        assertEquals(listOf("강의평가" to LocalDate.of(2026, 12, 28), "문의하기" to null), r.list.todos.map { it.text to it.due })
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
    fun statusListsEverything() {
        val list = Checklist(
            listOf(DailyItem("w", "운동", 1050, doneDay = day.toEpochDay()), DailyItem("x", "약", 480, enabled = false)),
            listOf(Todo("1", "b", null, done = true), Todo("2", "a", day)),
        )
        assertEquals(
            "2026-12-25\n\n매일 체크리스트\n[꺼짐] 08:00 약\n[완료] 17:30 운동\n\n할 일\n[미완료] 2026-12-25 a\n[완료] b\n",
            statusText(list, day),
        )
    }

    @Test
    fun payloadIsJson() {
        assertEquals("""{"token":"t","action":"sync","done":["a","b"],"status":"x\ny"}""", syncPayload("t", setOf("a", "b"), "x\ny"))
    }
}
