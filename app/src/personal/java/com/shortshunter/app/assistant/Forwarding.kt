package com.shortshunter.app.assistant

/** Where a captured notification came from. */
enum class Source { SMS, KAKAO, APP }

/**
 * One captured notification reduced to what the forwarder needs. [title] is the notification title (SMS sender /
 * KakaoTalk sender); [room] is the group room name, null for a 1:1 chat and for SMS. [app] is the name of the added
 * app for [Source.APP].
 */
data class IncomingNote(
    val source: Source,
    val title: String,
    val room: String?,
    val text: String,
    val app: String? = null,
)

/**
 * The newest message of a messaging-style notification. [fromMe] = written by the phone's owner (an inline reply).
 * [sender] and [text] are null when the app left them out.
 */
data class LastMessage(val sender: String?, val text: String?, val fromMe: Boolean)

// Invisible direction marks and zero-width characters: SMS apps wrap names in U+2068..U+2069. The zero-width joiner
// (U+200D) stays, emoji need it.
private val INVISIBLE = Regex("[\\u200B\\u200E\\u200F\\u202A-\\u202E\\u2060\\u2066-\\u2069\\uFEFF]")

/** [s] without invisible formatting characters, so names compare equal and code keywords cannot hide behind them. */
internal fun visible(s: String): String = s.replace(INVISIBLE, "")

/** Where KakaoTalk may put the room name; which of these are set differs by app and Android version. */
data class RoomFields(
    val conversationTitle: String? = null,
    val subText: String? = null,
    val shortcutLabel: String? = null,
    val summaryText: String? = null,
)

// Summary lines such as "안 읽은 메시지 3개" or the app name are not room names.
private val NOT_A_ROOM = Regex("^(카카오톡|KakaoTalk)$|\\d.*(메시지|message)|(메시지|message).*\\d", RegexOption.IGNORE_CASE)

/**
 * The group room name: the first field that is set and is not just the sender's name. The notification [title]
 * counts too when it differs from [sender], as "room" or "room: sender". Null = a 1:1 chat (or no room given).
 */
fun findRoom(title: String, sender: String?, fields: RoomFields): String? {
    val from = visible(sender.orEmpty()).trim().ifEmpty { visible(title).trim() }
    val titleRoom = visible(title).trim().removeSuffix(": $from")
    return listOf(fields.conversationTitle, fields.subText, fields.shortcutLabel, titleRoom, fields.summaryText)
        .map { visible(it.orEmpty()).trim() }
        .firstOrNull { it.isNotEmpty() && it != from && !NOT_A_ROOM.containsMatchIn(it) }
}

/**
 * Builds the note from the raw notification fields; null when the newest message is the owner's own reply (apps
 * re-post the notification after an inline reply). The message's sender wins over [title], because Android writes
 * the title of a group conversation as "room: sender".
 */
fun noteFrom(
    source: Source,
    title: String,
    text: String,
    fields: RoomFields,
    last: LastMessage?,
    app: String? = null,
): IncomingNote? {
    if (last?.fromMe == true) return null
    return IncomingNote(
        source = source,
        title = visible(last?.sender?.takeIf { it.isNotBlank() } ?: title),
        room = when (source) {
            Source.SMS -> null
            Source.KAKAO -> findRoom(title, last?.sender, fields)
            // Only chat apps have rooms; elsewhere these fields hold other things (an account, a course).
            Source.APP -> if (last != null) findRoom(title, last.sender, fields) else null
        },
        text = visible(last?.text?.takeIf { it.isNotBlank() } ?: text),
        app = app,
    )
}

/** The mail to send: [subject] and plain-text [body]. */
data class Mail(val subject: String, val body: String)

/**
 * A [mail] on its way out. [id] stays the same across retries so the web app can ignore a repeat; [receivedAt]
 * (epoch ms) is when the notification arrived on the phone and becomes the mail's date.
 */
data class Outgoing(val mail: Mail, val id: String, val receivedAt: Long)

/**
 * Assistant settings (personal build). Both lists hold exact KakaoTalk room names. Allow list on: only its rooms are
 * forwarded (empty = none); off: every room. Block list on: its rooms are never forwarded, even when also allowed.
 */
data class AssistantConfig(
    val enabled: Boolean = false,
    val webhookUrl: String = "",
    val token: String = "",
    val smsEnabled: Boolean = true,
    val kakaoEnabled: Boolean = true,
    val allowListEnabled: Boolean = true,
    val allowedRooms: Set<String> = emptySet(),
    val blockListEnabled: Boolean = true,
    val blockedRooms: Set<String> = emptySet(),
) {
    /** Whether the two lists let [room] through. */
    fun passesRoomLists(room: String): Boolean =
        (!allowListEnabled || room in allowedRooms) && !(blockListEnabled && room in blockedRooms)

    /** True when the webhook URL and token are usable. */
    val canSend: Boolean get() = isValidWebhookUrl(webhookUrl) && token.isNotBlank()
}

/** Only Google Apps Script web apps are accepted, so a typo can never send messages to another host. */
const val WEBHOOK_PREFIX = "https://script.google.com/macros/s/"

fun isValidWebhookUrl(url: String): Boolean = url.startsWith(WEBHOOK_PREFIX) && url.length > WEBHOOK_PREFIX.length

const val SUBJECT_SMS = "[문자] "
const val SUBJECT_KAKAO = "[카톡] "

/** Mail bodies are cut to this many characters. */
const val MAX_BODY_CHARS = 5000

// Matched after removing all whitespace, so "인증 번호" and "인증번호" are the same.
private val SECRET_KEYWORDS = listOf("인증번호", "인증코드", "보안코드", "재설정코드", "일회용코드", "승인번호")
private val WHITESPACE = Regex("\\s+")
// "OTP" as a word of its own in any letter case (not inside another Latin word).
private val OTP = Regex("(?<![A-Za-z])OTP(?![A-Za-z])", RegexOption.IGNORE_CASE)

/** True when [text] mentions a one-time / verification code; such notifications never leave the phone. */
fun containsSecretCode(text: String): Boolean {
    val compact = text.replace(WHITESPACE, "")
    return SECRET_KEYWORDS.any { compact.contains(it) } || OTP.containsMatchIn(text)
}

/** Splits the "one room name per line" settings text into the allowed-room set (trimmed, blanks dropped). */
fun parseRooms(text: String): Set<String> = text.lines().map { it.trim() }.filter { it.isNotEmpty() }.toSet()

/** The KakaoTalk room a note belongs to: the group room name, or the sender's name for a 1:1 chat. */
fun roomOf(note: IncomingNote): String = (note.room?.takeIf { it.isNotBlank() } ?: note.title).trim()

/**
 * Decides whether [note] is forwarded and builds its mail; null = dropped on the phone. Dropped: assistant off,
 * source switched off, empty text, a secret code in title or text, a KakaoTalk room the lists do not let through.
 */
fun mailFor(config: AssistantConfig, note: IncomingNote): Mail? {
    if (!config.enabled) return null
    // Some apps put everything in the title.
    if (note.text.isBlank() && (note.source != Source.APP || note.title.isBlank())) return null
    if (containsSecretCode(note.title) || containsSecretCode(note.text)) return null
    val text = note.text.take(MAX_BODY_CHARS)
    return when (note.source) {
        Source.SMS -> if (config.smsEnabled) Mail(SUBJECT_SMS + note.title.trim(), text) else null
        Source.KAKAO -> {
            val room = roomOf(note)
            if (!config.kakaoEnabled || !config.passesRoomLists(room)) return null
            // In a group room the title is the sender, so keep it in the body.
            val sender = note.title.trim()
            Mail(SUBJECT_KAKAO + room, if (sender != room && sender.isNotEmpty()) "$sender: $text" else text)
        }
        Source.APP -> {
            if (isOwnMail(note)) return null
            val title = note.title.trim()
            val head = note.room ?: title
            val body = if (note.room != null && title.isNotEmpty()) "$title: $text" else text
            Mail("[${note.app.orEmpty()}] $head".trim(), body.ifBlank { title })
        }
    }
}

/**
 * True when an added mail app announces a mail this forwarder sent: forwarding that would create another mail, and so
 * on without end. The subject of such a mail starts with one of our prefixes; "[app]" stops every other case after one.
 */
private fun isOwnMail(note: IncomingNote): Boolean =
    listOf(SUBJECT_SMS.trim(), SUBJECT_KAKAO.trim(), "[${note.app.orEmpty()}]")
        .any { it in note.title || it in note.text || it in note.room.orEmpty() }

/** JSON string literal for [s] (quotes included). */
internal fun jsonString(s: String): String = buildString(s.length + 2) {
    append('"')
    for (c in s) {
        when {
            c == '"' -> append("\\\"")
            c == '\\' -> append("\\\\")
            c == '\n' -> append("\\n")
            c == '\r' -> append("\\r")
            c == '\t' -> append("\\t")
            c < ' ' -> append("\\u").append(c.code.toString(16).padStart(4, '0'))
            else -> append(c)
        }
    }
    append('"')
}

/** Request body for the Apps Script web app (`tools/assistant/apps_script/Code.gs`). */
internal fun payload(token: String, item: Outgoing): String =
    "{\"token\":${jsonString(token)},\"id\":${jsonString(item.id)},\"receivedAt\":${item.receivedAt}," +
        "\"subject\":${jsonString(item.mail.subject)},\"body\":${jsonString(item.mail.body)}}"

/** Pause before retry number [attempt] (0-based) after a network failure. */
internal fun retryDelayMs(attempt: Int): Long = when (attempt) {
    0 -> 5_000L
    1 -> 30_000L
    2 -> 60_000L
    else -> 300_000L
}

/** The web app answers `{"ok":true}` on success; script errors come back as HTTP 200 HTML, so the body is checked. */
internal fun isOkResponse(code: Int, body: String): Boolean =
    code in 200..299 && body.replace(WHITESPACE, "").contains("\"ok\":true")
