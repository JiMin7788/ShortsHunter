package com.shortshunter.app.env

import android.media.AudioManager
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** FIX1 A7: E2 is "AudioManager.mode != NORMAL", not a whitelist. (Constants are inlined; no Android runtime.) */
class CallStateMonitorTest {

    @Test
    fun normalMode_isNotACall() {
        assertFalse(isCallMode(AudioManager.MODE_NORMAL))
    }

    @Test
    fun everyKnownNonNormalMode_isACall() {
        val modes = listOf(
            AudioManager.MODE_RINGTONE,
            AudioManager.MODE_IN_CALL,
            AudioManager.MODE_IN_COMMUNICATION,
            AudioManager.MODE_CALL_SCREENING,
            AudioManager.MODE_CALL_REDIRECT,
            AudioManager.MODE_COMMUNICATION_REDIRECT,
        )
        for (m in modes) assertTrue("mode $m", isCallMode(m))
    }

    @Test
    fun unknownOemOrFutureModes_areCalls() {
        for (m in listOf(7, 42, 1_000, Int.MAX_VALUE)) assertTrue("mode $m", isCallMode(m))
    }

    @Test
    fun negativeValues_areNotModes() {
        for (m in listOf(AudioManager.MODE_CURRENT, AudioManager.MODE_INVALID, -3, Int.MIN_VALUE)) {
            assertFalse("mode $m", isCallMode(m))
        }
    }
}
