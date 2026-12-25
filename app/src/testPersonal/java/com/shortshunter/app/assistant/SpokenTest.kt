package com.shortshunter.app.assistant

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate

class SpokenTest {
    private val friday = LocalDate.of(2026, 12, 25)
    private fun check(spoken: String, vararg lines: String) =
        assertEquals(lines.joinToString("\n"), spokenLines(spoken, friday))

    @Test
    fun dailyItems() {
        check("매일 아침 7시 반에 물 마시기", "매일 07:30 물 마시기")
        check("매일 저녁 일곱 시에 영양제 먹기 추가해 줘", "매일 19:00 영양제 먹기")
        check("매일 밤 12시 취침", "매일 00:00 취침")
        check("물 마시기 매일 오후 3시 20분", "매일 15:20 물 마시기")
        check("매일 18:30 운동", "매일 18:30 운동")
        check("매일 열두 시 점심 약", "매일 12:00 점심 약")
        check("매일 스트레칭", "매일 스트레칭")
    }

    @Test
    fun datedTodos() {
        check("내일까지 과제 제출 추가해 줘", "2026-12-26 과제 제출")
        check("내일모레 병원", "2026-12-27 병원")
        check("3일 뒤 택배 보내기", "2026-12-28 택배 보내기")
        check("금요일까지 보고서", "2026-12-25 보고서")
        check("월요일에 도서관 책 반납", "2026-12-28 도서관 책 반납")
        check("다음 주 금요일까지 발표 자료", "2027-01-01 발표 자료")
        check("12월 31일까지 문화누리카드 쓰기", "2026-12-31 문화누리카드 쓰기")
        check("1월 3일 시험", "2027-01-03 시험")
    }

    @Test
    fun plainAndSeveral() {
        check("우유 사기 할 일에 넣어 줘", "우유 사기")
        check("내일 3시 치과 그리고 우유 사기", "2026-12-26 3시 치과", "우유 사기")
        check("내일", "내일")
        check("2월 30일 회의", "2월 30일 회의")
        check("  ")
    }

    @Test
    fun resultIsWhatTheChecklistReads() {
        val added = addLines(Checklist(emptyList()), spokenLines("매일 아침 7시 약 그리고 내일 과제", friday), false) { "x" }
        assertEquals(listOf("약", "과제"), added.names)
        assertEquals(420, added.list.items.single().minute)
        assertEquals(friday.plusDays(1), added.list.todos.single().due)
    }
}
