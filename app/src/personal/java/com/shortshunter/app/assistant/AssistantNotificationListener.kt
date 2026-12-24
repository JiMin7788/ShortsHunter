package com.shortshunter.app.assistant

import android.app.Notification
import android.content.ComponentName
import android.content.Context
import android.os.Build
import android.provider.Telephony
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.app.Person

internal const val KAKAO_PACKAGE = "com.kakao.talk"

/** KakaoTalk room names seen since the process started (names only), newest first; shown in the settings screen. */
object RecentRooms {
    private const val LIMIT = 10
    val names = mutableStateListOf<String>()

    /**
     * Name fields of the last KakaoTalk notification ("field: value" lines, never the message text), shown on the
     * settings screen to check where this phone's KakaoTalk puts the room name. Memory only.
     */
    var lastFields by mutableStateOf("")

    fun add(room: String) {
        if (room.isEmpty()) return
        names.remove(room)
        names.add(0, room)
        while (names.size > LIMIT) names.removeAt(names.lastIndex)
    }
}

/** Whether the system currently has the listener connected; shown in the settings screen. */
object ListenerStatus {
    var connected by mutableStateOf(false)

    fun hasAccess(context: Context): Boolean =
        NotificationManagerCompat.getEnabledListenerPackages(context).contains(context.packageName)

    /** Asks the system to connect the listener again when access is granted but the connection is gone. */
    fun reconnectIfNeeded(context: Context) {
        if (connected || !hasAccess(context)) return
        NotificationListenerService.requestRebind(ComponentName(context, AssistantNotificationListener::class.java))
    }
}

/**
 * Personal build: forwards notifications of the default SMS app, KakaoTalk and the added apps
 * ([ForwardedAppsStore]: HelloLMS and whatever the owner picks) to the user's own Gmail through
 * [WebhookSender]. Everything else is ignored; [noteFrom] drops the owner's own replies, [mailFor] drops secret
 * codes and rooms that are not allowed. Notification text is only held in memory until it is sent.
 */
class AssistantNotificationListener : NotificationListenerService() {

    // Notification key → hash of the last content forwarded for it: an update that repeats the same message
    // (re-post, reminder) is not sent twice.
    private val lastForwarded = object : LinkedHashMap<String, Int>() {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Int>?): Boolean = size > 200
    }

    override fun onListenerConnected() {
        ListenerStatus.connected = true
    }

    override fun onListenerDisconnected() {
        ListenerStatus.connected = false
        ListenerStatus.reconnectIfNeeded(this)
    }

    override fun onDestroy() {
        ListenerStatus.connected = false
        super.onDestroy()
    }

    override fun onNotificationPosted(sbn: StatusBarNotification) {
        val app = ForwardedAppsStore.get(this).apps.value.firstOrNull { it.pkg == sbn.packageName && it.enabled }
        val source = when (sbn.packageName) {
            KAKAO_PACKAGE -> Source.KAKAO
            Telephony.Sms.getDefaultSmsPackage(this) -> Source.SMS
            else -> if (app != null) Source.APP else return
        }
        val n = sbn.notification
        if (n.flags and Notification.FLAG_GROUP_SUMMARY != 0) return
        // Downloads, playback and other running notifications of an added app are not messages.
        if (source == Source.APP && n.flags and Notification.FLAG_ONGOING_EVENT != 0) return
        val store = AssistantStore(this)
        store.saveLastReceivedAt(sbn.postTime)

        val extras = n.extras
        val style = NotificationCompat.MessagingStyle.extractMessagingStyleFromNotification(n)
        val message = style?.messages?.lastOrNull()
        val title = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString().orEmpty()
        val fields = RoomFields(
            conversationTitle = extras.getCharSequence(Notification.EXTRA_CONVERSATION_TITLE)?.toString(),
            subText = extras.getCharSequence(Notification.EXTRA_SUB_TEXT)?.toString(),
            shortcutLabel = shortcutLabel(sbn.key),
            summaryText = extras.getCharSequence(Notification.EXTRA_SUMMARY_TEXT)?.toString(),
        )
        if (source == Source.KAKAO) {
            RecentRooms.lastFields = listOf(
                "title" to title,
                "sender" to message?.person?.name,
                "conversationTitle" to fields.conversationTitle,
                "subText" to fields.subText,
                "shortcut" to fields.shortcutLabel,
                "summaryText" to fields.summaryText,
            ).joinToString("\n") { (name, value) -> "$name: ${value ?: "-"}" }
        }
        val note = noteFrom(
            source = source,
            title = title,
            text = (extras.getCharSequence(Notification.EXTRA_BIG_TEXT) ?: extras.getCharSequence(Notification.EXTRA_TEXT))
                ?.toString().orEmpty(),
            fields = fields,
            last = message?.let {
                LastMessage(it.person?.name?.toString(), it.text?.toString(), isOwner(it.person, style.user))
            },
            app = app?.label,
        ) ?: return
        if (source == Source.KAKAO && note.text.isNotBlank()) RecentRooms.add(roomOf(note))

        val mail = mailFor(store.load(), note) ?: return
        val messageTime = message?.timestamp ?: n.`when`
        val hash = 31 * mail.hashCode() + messageTime.hashCode()
        if (lastForwarded.put(sbn.key, hash) == hash) return
        WebhookSender.send(this, mail, sbn.postTime)
    }

    /** Label of the conversation shortcut the notification belongs to (API 31+), usually the chat room's name. */
    private fun shortcutLabel(key: String): String? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return null
        val ranking = Ranking()
        if (!currentRanking.getRanking(key, ranking)) return null
        return ranking.conversationShortcutInfo?.shortLabel?.toString()
    }

    /** Android marks the owner's messages with no sender; some apps use the style's own user (same key) instead. */
    private fun isOwner(sender: Person?, user: Person): Boolean =
        sender == null || (sender.key != null && sender.key == user.key)
}
