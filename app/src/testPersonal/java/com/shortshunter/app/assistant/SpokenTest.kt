package com.shortshunter.app.assistant

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate

class SpokenTest {
    private val friday = LocalDate.of(2026, 12, 25)
    private fun check(spoken: String, vararg lines: String) =
        assertEquals(lines.joinToString("\n"), spokenLines(spoken, friday.atTime(10, 0)))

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
    fun oneAlarm() {
        check("내일 오후 3시 회의 30분 전에 알려 줘", "알람 2026-12-26 15:00 30분전 회의")
        check("오늘 15시 26분 조치원행 기차", "알람 2026-12-25 15:26 30분전 조치원행 기차")
        check("기차 15:26 한 시간 전에 알려줘", "알람 2026-12-25 15:26 60분전 기차")
        check("내일 3시 치과", "알람 2026-12-26 15:00 치과")
        check("23시 수면", "알람 2026-12-25 23:00 수면")
        check("아침 8시 약 먹기", "알람 2026-12-26 08:00 약 먹기")
        check("내일 아침 7시에 깨워 줘", "알람 2026-12-26 07:00 알람")
        check("30분 뒤에 전화하기 알려 줘", "알람 2026-12-25 10:30 0분전 전화하기")
        check("일주일 전에 산 책 읽기", "2026-12-25 일주일 전에 산 책 읽기")
    }

    @Test
    fun weekdaysAndConditions() {
        check("평일 아침 7시에 기상", "평일 07:00 기상")
        check("매주 월요일 수요일 저녁 8시 영어", "매주 월수 20:00 영어")
        check("매주 월요일마다 오전 9시 일기 쓰기", "매주 월 09:00 일기 쓰기")
        check("매주 월수금 18:00 운동", "매주 월수금 18:00 운동")
        check("운동 끝나면 30분 뒤에 보충 먹기 알려 줘", "조건 운동 완료 30분뒤 보충 먹기")
        check("운동이 끝나면 샤워", "조건 운동 완료 1분뒤 샤워")
    }

    @Test
    fun plainAndSeveral() {
        check("우유 사기 할 일에 넣어 줘", "2026-12-25 우유 사기")
        check("언젠가 여행 계획 세우기", "언젠가 여행 계획 세우기")
        check("내일 치과 그리고 우유 사기", "2026-12-26 치과", "2026-12-25 우유 사기")
        check("내일", "2026-12-25 내일")
        check("2월 30일 회의", "2026-12-25 2월 30일 회의")
        check("  ")
    }

    @Test
    fun resultIsWhatTheChecklistReads() {
        val added = addLines(Checklist(emptyList()), spokenLines("매일 아침 7시 약 그리고 내일 과제", friday.atTime(10, 0)), friday.atTime(10, 0), false) { "x" }
        assertEquals(listOf("약", "과제"), added.names)
        assertEquals(420, added.list.items.single().minute)
        assertEquals(friday.plusDays(1), added.list.todos.single().due)
    }

    @Test
    fun typedTextIsReadLikeSpeech() {
        val typed = "내일 3시 치과\n2026-12-28 14:30 10분전 기차\n할일 언젠가 여행\n빵 그리고 우유\n매일 07:00 물"
        assertEquals(
            "알람 2026-12-26 15:00 치과\n2026-12-28 14:30 10분전 기차\n할일 언젠가 여행\n2026-12-25 빵 그리고 우유\n매일 07:00 물",
            typedLines(typed, friday.atTime(10, 0)),
        )
    }
}
