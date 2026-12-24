package com.shortshunter.app.assistant

import android.app.Notification
import android.provider.Telephony
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import androidx.compose.runtime.mutableStateListOf

/** KakaoTalk room names seen since the process started (names only), newest first; shown in the settings screen. */
object RecentRooms {
    private const val LIMIT = 10
    val names = mutableStateListOf<String>()

    fun add(room: String) {
        if (room.isEmpty()) return
        names.remove(room)
        names.add(0, room)
        while (names.size > LIMIT) names.removeAt(names.lastIndex)
    }
}

/**
 * Personal build: forwards notifications of the default SMS app and KakaoTalk to the user's own Gmail through
 * [WebhookSender]. Everything else is ignored; [mailFor] drops secret codes and rooms that are not allowed.
 * Notification text is only held in memory until it is sent.
 */
class AssistantNotificationListener : NotificationListenerService() {

    // Notification key → hash of the last content forwarded for it: an update that repeats the same message
    // (re-post, reminder) is not sent twice.
    private val lastForwarded = object : LinkedHashMap<String, Int>() {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Int>?): Boolean = size > 200
    }

    override fun onNotificationPosted(sbn: StatusBarNotification) {
        val source = when (sbn.packageName) {
            KAKAO_PACKAGE -> Source.KAKAO
            Telephony.Sms.getDefaultSmsPackage(this) -> Source.SMS
            else -> return
        }
        val n = sbn.notification
        if (n.flags and Notification.FLAG_GROUP_SUMMARY != 0) return
        val extras = n.extras
        val title = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString().orEmpty()
        val text = (extras.getCharSequence(Notification.EXTRA_BIG_TEXT) ?: extras.getCharSequence(Notification.EXTRA_TEXT))
            ?.toString().orEmpty()
        val room = if (source == Source.KAKAO) {
            (extras.getCharSequence(Notification.EXTRA_CONVERSATION_TITLE) ?: extras.getCharSequence(Notification.EXTRA_SUB_TEXT))
                ?.toString()
        } else {
            null
        }
        val note = IncomingNote(source, title, room, text)
        if (source == Source.KAKAO && text.isNotBlank()) RecentRooms.add(roomOf(note))

        val config = AssistantStore(this).load()
        val mail = mailFor(config, note) ?: return
        val hash = 31 * mail.hashCode() + n.`when`.hashCode()
        if (lastForwarded.put(sbn.key, hash) == hash) return
        WebhookSender.send(this, config, mail)
    }

    private companion object {
        const val KAKAO_PACKAGE = "com.kakao.talk"
    }
}
