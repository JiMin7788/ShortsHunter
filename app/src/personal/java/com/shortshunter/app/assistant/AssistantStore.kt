package com.shortshunter.app.assistant

import android.content.Context
import android.content.SharedPreferences
import androidx.core.content.edit

/**
 * Assistant settings in app-private SharedPreferences (file `assistant`; the app has backup disabled). Also keeps
 * the outcome of the last send and the time of the last notification (never message content).
 */
class AssistantStore(context: Context) {

    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences("assistant", Context.MODE_PRIVATE)

    fun load(): AssistantConfig {
        val d = AssistantConfig()
        return AssistantConfig(
            enabled = prefs.getBoolean(ENABLED, d.enabled),
            webhookUrl = prefs.getString(URL, d.webhookUrl).orEmpty(),
            token = prefs.getString(TOKEN, d.token).orEmpty(),
            smsEnabled = prefs.getBoolean(SMS, d.smsEnabled),
            kakaoEnabled = prefs.getBoolean(KAKAO, d.kakaoEnabled),
            allowListEnabled = prefs.getBoolean(ALLOW_LIST, d.allowListEnabled),
            allowedRooms = prefs.getStringSet(ROOMS, null)?.toSet() ?: d.allowedRooms,
            blockListEnabled = prefs.getBoolean(BLOCK_LIST, d.blockListEnabled),
            blockedRooms = prefs.getStringSet(BLOCKED_ROOMS, null)?.toSet() ?: d.blockedRooms,
        )
    }

    fun save(c: AssistantConfig) {
        prefs.edit {
            putBoolean(ENABLED, c.enabled)
            putString(URL, c.webhookUrl)
            putString(TOKEN, c.token)
            putBoolean(SMS, c.smsEnabled)
            putBoolean(KAKAO, c.kakaoEnabled)
            putBoolean(ALLOW_LIST, c.allowListEnabled)
            putStringSet(ROOMS, c.allowedRooms)
            putBoolean(BLOCK_LIST, c.blockListEnabled)
            putStringSet(BLOCKED_ROOMS, c.blockedRooms)
        }
    }

    /** Last send outcome, or null when nothing was sent yet. */
    fun lastResult(): Pair<Long, SendResult>? {
        val at = prefs.getLong(LAST_AT, 0L)
        val name = prefs.getString(LAST_RESULT, null) ?: return null
        val result = SendResult.entries.firstOrNull { it.name == name } ?: return null
        return at to result
    }

    fun saveLastResult(atMillis: Long, result: SendResult) {
        prefs.edit { putLong(LAST_AT, atMillis).putString(LAST_RESULT, result.name) }
    }

    /** When the last SMS / KakaoTalk notification reached the listener (0 = never), forwarded or not. */
    fun lastReceivedAt(): Long = prefs.getLong(LAST_RECEIVED_AT, 0L)

    fun saveLastReceivedAt(atMillis: Long) = prefs.edit { putLong(LAST_RECEIVED_AT, atMillis) }

    private companion object {
        const val ENABLED = "enabled"
        const val URL = "webhook_url"
        const val TOKEN = "token"
        const val SMS = "sms_enabled"
        const val KAKAO = "kakao_enabled"
        const val ALLOW_LIST = "allow_list_enabled"
        const val ROOMS = "allowed_rooms"
        const val BLOCK_LIST = "block_list_enabled"
        const val BLOCKED_ROOMS = "blocked_rooms"
        const val LAST_AT = "last_at"
        const val LAST_RECEIVED_AT = "last_received_at"
        const val LAST_RESULT = "last_result"
    }
}
