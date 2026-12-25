package com.shortshunter.app.assistant

import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.Log
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.app.NotificationCompat
import androidx.core.content.edit
import com.shortshunter.app.R
import com.shortshunter.app.ui.components.SectionHeader
import com.shortshunter.app.ui.components.SwitchRow
import org.json.JSONException
import org.json.JSONObject
import java.time.LocalDate
import java.time.LocalDateTime
import java.util.UUID
import kotlin.concurrent.thread

/**
 * Two-way link with Claude (Duet) through the owner's mailbox and the same Apps Script web app: Duet writes a Gmail
 * draft titled `[갓생ON]`, the app adds its lines and the script deletes the draft; the script also keeps one mail
 * with the current checklist for Duet to read. Drafts, not received mails: only the mailbox owner can write them.
 * Runs when the app opens and about every 15 minutes while the phone is awake. Main thread only.
 */
object DuetSync {
    private const val TAG = "DuetSync"
    private const val CHANNEL = "duet"
    private const val NOTIFICATION_ID = 72
    private const val MAX_REPLY = 200_000
    private const val ENABLED = "enabled"
    private const val DONE = "done"
    private const val LAST_AT = "last_at"
    private const val LAST_RESULT = "last_result"
    private val main = Handler(Looper.getMainLooper())

    var running by mutableStateOf(false)
        private set

    /** Changes after every sync, so the screen reads [last] again. */
    var tick by mutableIntStateOf(0)
        private set

    private fun prefs(context: Context) = context.getSharedPreferences("duet", Context.MODE_PRIVATE)

    fun isEnabled(context: Context): Boolean = prefs(context).getBoolean(ENABLED, true)

    fun setEnabled(context: Context, on: Boolean) = prefs(context).edit { putBoolean(ENABLED, on) }

    fun last(context: Context): Pair<Long, SendResult>? {
        val p = prefs(context)
        val result = SendResult.entries.firstOrNull { it.name == p.getString(LAST_RESULT, null) } ?: return null
        return p.getLong(LAST_AT, 0L) to result
    }

    /** Repeats while the phone is awake; does not wake it. Replaces an earlier schedule. */
    fun schedule(context: Context) {
        val sync = PendingIntent.getBroadcast(
            context, 2, Intent(context, DuetSyncReceiver::class.java), PendingIntent.FLAG_IMMUTABLE,
        )
        context.getSystemService(AlarmManager::class.java).setInexactRepeating(
            AlarmManager.ELAPSED_REALTIME, SystemClock.elapsedRealtime() + 60_000L,
            AlarmManager.INTERVAL_FIFTEEN_MINUTES, sync,
        )
    }

    fun sync(context: Context) {
        val app = context.applicationContext
        val config = AssistantStore(app).load()
        if (running || !isEnabled(app) || !config.canSend) return
        running = true
        val done = prefs(app).getStringSet(DONE, null)?.toSet().orEmpty()
        val status = statusText(ChecklistStore.get(app).state.value, LocalDate.now())
        thread(name = "duet-sync") {
            val body = syncPayload(config.token, done, status)
            val (posted, text) = WebhookSender.request(config.webhookUrl, body, MAX_REPLY)
            val drafts = if (posted == SendResult.OK) parse(text) else emptyList()
            main.post {
                running = false
                // An older script answers OK without "drafts" only if it is not ours: treat it as rejected.
                val result = if (drafts == null) SendResult.REJECTED else posted
                val again = drafts != null && posted == SendResult.OK && apply(app, drafts, done)
                prefs(app).edit { putLong(LAST_AT, System.currentTimeMillis()).putString(LAST_RESULT, result.name) }
                tick++
                if (again) sync(app) // reports the added drafts, so the script deletes them
            }
        }
    }

    /** Adds the drafts not in [done] yet; true when any was added. Drafts still listed stay remembered as done. */
    private fun apply(context: Context, drafts: List<DuetDraft>, done: Set<String>): Boolean {
        val ours = drafts.filter(::isForApp)
        val new = ours.filter { it.id !in done }
        val names = mutableListOf<String>()
        if (new.isNotEmpty()) {
            ChecklistStore.get(context).update { list ->
                new.fold(list) { l, draft ->
                    val added = addLines(l, draft.text, LocalDateTime.now(), keywordsOnly = true) { UUID.randomUUID().toString() }
                    names += added.names
                    added.list
                }
            }
        }
        prefs(context).edit { putStringSet(DONE, ours.map { it.id }.toSet()) }
        if (names.isNotEmpty()) notifyAdded(context, names)
        return new.isNotEmpty()
    }

    private fun parse(text: String): List<DuetDraft>? = try {
        JSONObject(text).optJSONArray("drafts")?.let { a ->
            (0 until a.length()).map { a.getJSONObject(it) }.map { DuetDraft(it.getString("id"), it.getString("text")) }
        }
    } catch (e: JSONException) {
        Log.w(TAG, "unreadable reply", e)
        null
    }

    private fun notifyAdded(context: Context, names: List<String>) {
        val manager = context.getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(
            NotificationChannel(CHANNEL, context.getString(R.string.duet_channel), NotificationManager.IMPORTANCE_DEFAULT),
        )
        val open = PendingIntent.getActivity(
            context, 3, Intent(context, AssistantActivity::class.java), PendingIntent.FLAG_IMMUTABLE,
        )
        manager.notify(
            NOTIFICATION_ID,
            NotificationCompat.Builder(context, CHANNEL)
                .setSmallIcon(R.drawable.ic_launcher_monochrome)
                .setContentTitle(context.getString(R.string.duet_added))
                .setContentText(names.joinToString(", "))
                .setContentIntent(open)
                .setAutoCancel(true)
                .build(),
        )
    }
}

class DuetSyncReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) = DuetSync.sync(context)
}

/** Alerts tab: switch, instructions to paste into Claude, and the last sync. */
@Composable
internal fun DuetSection(canSync: Boolean) {
    val context = LocalContext.current
    var enabled by remember { mutableStateOf(DuetSync.isEnabled(context)) }
    val last = remember(DuetSync.tick) { DuetSync.last(context) }
    SectionHeader(stringResource(R.string.duet_section))
    SwitchRow(
        label = stringResource(R.string.duet_enabled),
        caption = stringResource(R.string.duet_caption),
        checked = enabled,
        onCheckedChange = {
            enabled = it
            DuetSync.setEnabled(context, it)
        },
    )
    if (!enabled) return
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Button(enabled = canSync && !DuetSync.running, onClick = { DuetSync.sync(context) }) {
            Text(stringResource(R.string.duet_now))
        }
        TextButton(onClick = {
            context.getSystemService(ClipboardManager::class.java)
                .setPrimaryClip(ClipData.newPlainText(null, context.getString(R.string.duet_prompt)))
        }) { Text(stringResource(R.string.duet_copy)) }
    }
    if (last != null) {
        val (at, result) = last
        val label = when (result) {
            SendResult.OK -> R.string.duet_result_ok
            SendResult.REJECTED -> R.string.duet_result_rejected
            SendResult.NETWORK -> R.string.assistant_result_network
            SendResult.NOT_CONFIGURED -> R.string.assistant_result_not_configured
        }
        Text(
            stringResource(R.string.duet_last, formatTime(at), stringResource(label)),
            style = MaterialTheme.typography.bodySmall,
            color = if (result == SendResult.OK) {
                MaterialTheme.colorScheme.onSurfaceVariant
            } else {
                MaterialTheme.colorScheme.error
            },
        )
    }
}
