package com.shortshunter.app.assistant

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ForwardingTest {

    private val on = AssistantConfig(
        enabled = true,
        webhookUrl = WEBHOOK_PREFIX + "abc/exec",
        token = "t",
        allowedRooms = setOf("가족방", "엄마"),
    )

    @Test
    fun everySecretKeywordIsDetected() {
        for (k in listOf("인증번호", "인증코드", "보안코드", "재설정코드", "일회용코드", "승인번호", "OTP")) {
            assertTrue(k, containsSecretCode("[Web발신] $k 123456 입니다"))
        }
    }

    @Test
    fun secretKeywordsMatchAcrossWhitespaceAndCase() {
        assertTrue(containsSecretCode("인증 번호는 [1234]"))
        assertTrue(containsSecretCode("비밀번호 재설정 코드: 9981"))
        assertTrue(containsSecretCode("일회용\n코드 4455"))
        assertTrue(containsSecretCode("Your otp is 1234"))
        assertTrue(containsSecretCode("OTP:1234"))
    }

    @Test
    fun ordinaryTextIsNotASecret() {
        assertFalse(containsSecretCode("오늘 저녁 7시에 보자"))
        assertFalse(containsSecretCode("hotpot for dinner?"))
        assertFalse(containsSecretCode("택배가 도착했습니다"))
    }

    @Test
    fun smsBecomesMailWithSenderSubject() {
        val mail = mailFor(on, IncomingNote(Source.SMS, "010-1234-5678", null, "내일 회의 10시"))
        assertEquals(Mail("[문자] 010-1234-5678", "내일 회의 10시"), mail)
    }

    @Test
    fun secretSmsIsDropped() {
        assertNull(mailFor(on, IncomingNote(Source.SMS, "1588-0000", null, "인증번호 [482913]을 입력하세요")))
        assertNull(mailFor(on, IncomingNote(Source.SMS, "OTP 안내", null, "482913")))
    }

    @Test
    fun kakaoGroupRoomUsesRoomSubjectAndKeepsSender() {
        val mail = mailFor(on, IncomingNote(Source.KAKAO, "누나", "가족방", "밥 먹었어?"))
        assertEquals(Mail("[카톡] 가족방", "누나: 밥 먹었어?"), mail)
    }

    @Test
    fun kakaoDirectChatUsesSenderAsRoom() {
        assertEquals(Mail("[카톡] 엄마", "전화 줘"), mailFor(on, IncomingNote(Source.KAKAO, "엄마", null, "전화 줘")))
    }

    @Test
    fun kakaoRoomNotAllowedIsDropped() {
        assertNull(mailFor(on, IncomingNote(Source.KAKAO, "누나", "동창회", "안녕")))
        assertNull(mailFor(on.copy(allowedRooms = emptySet()), IncomingNote(Source.KAKAO, "엄마", null, "안녕")))
    }

    @Test
    fun secretKakaoIsDroppedEvenInAllowedRoom() {
        assertNull(mailFor(on, IncomingNote(Source.KAKAO, "누나", "가족방", "보안 코드 1234 좀 불러줘")))
    }

    @Test
    fun switchesAndBlankTextDrop() {
        val sms = IncomingNote(Source.SMS, "a", null, "hi")
        val kakao = IncomingNote(Source.KAKAO, "엄마", null, "hi")
        assertNull(mailFor(on.copy(enabled = false), sms))
        assertNull(mailFor(on.copy(smsEnabled = false), sms))
        assertNull(mailFor(on.copy(kakaoEnabled = false), kakao))
        assertNull(mailFor(on, sms.copy(text = "  ")))
    }

    @Test
    fun bodyIsCut() {
        val mail = mailFor(on, IncomingNote(Source.SMS, "a", null, "가".repeat(MAX_BODY_CHARS + 10)))
        assertEquals(MAX_BODY_CHARS, mail!!.body.length)
    }

    @Test
    fun parseRoomsTrimsAndDropsBlanks() {
        assertEquals(setOf("가족방", "엄마"), parseRooms(" 가족방 \n\n엄마\n  "))
        assertEquals(emptySet<String>(), parseRooms(""))
    }

    @Test
    fun webhookUrlMustBeAppsScript() {
        assertTrue(isValidWebhookUrl("https://script.google.com/macros/s/AKfy/exec"))
        assertFalse(isValidWebhookUrl("https://script.google.com/macros/s/"))
        assertFalse(isValidWebhookUrl("http://script.google.com/macros/s/AKfy/exec"))
        assertFalse(isValidWebhookUrl("https://example.com/macros/s/AKfy/exec"))
        assertFalse(on.copy(token = " ").canSend)
        assertTrue(on.canSend)
    }

    @Test
    fun payloadEscapesJson() {
        assertEquals(
            "{\"token\":\"t\\\"k\",\"subject\":\"[문자] a\\\\b\",\"body\":\"l1\\nl2\\t\\u0001\"}",
            payload("t\"k", Mail("[문자] a\\b", "l1\nl2\t\u0001")),
        )
    }

    @Test
    fun okResponseNeedsOkTrueBody() {
        assertTrue(isOkResponse(200, "{\"ok\":true}"))
        assertTrue(isOkResponse(200, "{ \"ok\": true }"))
        assertFalse(isOkResponse(200, "{\"ok\":false,\"error\":\"unauthorized\"}"))
        assertFalse(isOkResponse(200, "<html>Error</html>"))
        assertFalse(isOkResponse(500, "{\"ok\":true}"))
    }
}
