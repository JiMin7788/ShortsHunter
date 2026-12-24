package com.shortshunter.app.assistant

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ForwardedAppsTest {
    private val on = AssistantConfig(enabled = true)

    private fun mail(title: String, text: String, fields: RoomFields = RoomFields(), last: LastMessage? = null) =
        noteFrom(Source.APP, title, text, fields, last, app = "HelloLMS")?.let { mailFor(on, it) }

    @Test
    fun helloLmsIsRecognisedByNameOrPackage() {
        assertTrue(isHelloLms("HelloLMS", "x"))
        assertTrue(isHelloLms("Hello LMS", "x"))
        assertTrue(isHelloLms("헬로 LMS", "x"))
        assertTrue(isHelloLms("평택대학교", "kr.example.hello_lms"))
        assertFalse(isHelloLms("LMS", "kr.example.lms"))
    }

    @Test
    fun subjectCarriesTheAppName() {
        assertEquals(Mail("[HelloLMS] 새 과제", "제출 기한 12/28"), mail("새 과제", "제출 기한 12/28", RoomFields(subText = "자료구조")))
        assertEquals(Mail("[HelloLMS] 공지 등록", "공지 등록"), mail("공지 등록", " "))
        assertEquals(Mail("[HelloLMS]", "공지"), mail("", "공지"))
        assertNull(mail("", ""))
    }

    @Test
    fun chatAppsKeepRoomAndSender() {
        val last = LastMessage("누나", "안녕", fromMe = false)
        assertEquals(Mail("[HelloLMS] 스터디", "누나: 안녕"), mail("스터디: 누나", "안녕", RoomFields("스터디"), last))
        assertNull(mail("누나", "응", last = LastMessage(null, "응", fromMe = true)))
    }

    @Test
    fun secretCodesAndSwitchedOffForwardingAreDropped() {
        assertNull(mail("로그인", "인증 번호 1234"))
        assertNull(mail("OTP", "1234"))
        assertNull(mailFor(AssistantConfig(), IncomingNote(Source.APP, "a", null, "b", "c")))
    }

    @Test
    fun ownMailsAnnouncedByAMailAppAreNotForwardedAgain() {
        assertNull(mail("me", "[카톡] 가족방\n누나: 안녕"))
        assertNull(mail("me", "[문자] 아빠"))
        assertNull(mail("me", "[HelloLMS] 새 과제"))
        assertEquals(Mail("[HelloLMS] 교수님", "[공지] 휴강"), mail("교수님", "[공지] 휴강"))
    }

    @Test
    fun storedFormatRoundTrips() {
        val apps = listOf(ForwardedApp("a.b", "Hello LMS"), ForwardedApp("c.d", "은행", enabled = false))
        assertEquals(apps, decodeApps(encodeApps(apps)))
        assertEquals(emptyList<ForwardedApp>(), decodeApps(""))
    }
}
