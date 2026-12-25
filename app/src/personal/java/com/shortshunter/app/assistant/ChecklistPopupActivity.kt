package com.shortshunter.app.assistant

import android.content.Context
import android.content.Intent
import android.media.AudioManager
import android.os.Build
import android.os.Bundle
import android.os.SystemClock
import android.util.Log
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import com.shortshunter.app.R
import com.shortshunter.app.effects.isCallAudioMode
import com.shortshunter.app.ui.theme.BrandPalette
import com.shortshunter.app.ui.theme.ShortsHunterTheme
import java.time.LocalDate
import java.time.LocalDateTime

/**
 * Full-screen checklist. Alarm mode ([EXTRA_ALARM]): siren colours, over the lock screen, only the ringing items, no way
 * to close it but checking them. Otherwise the reminder shown when Shorts opens: everything left, with a close button.
 */
class ChecklistPopupActivity : ComponentActivity() {

    private var alarm by mutableStateOf(false)

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        apply(intent)
        setContent {
            ShortsHunterTheme {
                if (alarm) AlarmScreen(onDone = ::finish) else ReminderScreen(onClose = ::finish)
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        apply(intent)
    }

    override fun onResume() {
        super.onResume()
        if (alarm) ChecklistStore.get(this).lastShownAt = System.currentTimeMillis()
    }

    override fun onStop() {
        super.onStop()
        if (!alarm) ShortsReminder.closed()
    }

    private fun apply(intent: Intent) {
        alarm = intent.getBooleanExtra(EXTRA_ALARM, false)
        // The reminder shows to-dos, so only the alarm may appear over the lock screen.
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            setShowWhenLocked(alarm)
            setTurnScreenOn(alarm)
        } else if (alarm) {
            @Suppress("DEPRECATION")
            window.addFlags(
                WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON,
            )
        }
        val store = ChecklistStore.get(this)
        val ringing = store.state.value.ringing(LocalDateTime.now())
        val keepOn = alarm && ringing.any { (it.call ?: store.commonCall).mode != AlarmMode.SCREEN }
        if (keepOn) window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        else window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
    }

    companion object {
        private const val EXTRA_ALARM = "alarm"

        fun intent(context: Context, alarm: Boolean): Intent = Intent(context, ChecklistPopupActivity::class.java)
            .putExtra(EXTRA_ALARM, alarm)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
}

/** Opens the checklist before Shorts when something is left; not again within [PAUSE_MS] of closing it. */
object ShortsReminder {
    private const val PAUSE_MS = 10 * 60 * 1000L
    private var closedAt = -PAUSE_MS

    fun closed() {
        closedAt = SystemClock.elapsedRealtime()
    }

    fun onShortsEntered(context: Context) {
        val list = ChecklistStore.get(context).state.value
        if (!list.showBeforeShorts || SystemClock.elapsedRealtime() - closedAt < PAUSE_MS) return
        if (list.remaining(LocalDate.now()).isEmpty() && list.openTodos().isEmpty()) return
        if (isCallAudioMode(context.getSystemService(AudioManager::class.java).mode)) return // P4
        if (ChecklistAlarmService.running) return
        try {
            context.startActivity(ChecklistPopupActivity.intent(context, alarm = false))
        } catch (e: RuntimeException) {
            Log.w("ShortsReminder", "checklist not opened", e)
        }
    }
}

@Composable
private fun AlarmScreen(onDone: () -> Unit) {
    val context = LocalContext.current
    val store = ChecklistStore.get(context)
    val list by store.state.collectAsState()
    val ringing = list.ringing(LocalDateTime.now())
    LaunchedEffect(ringing.isEmpty()) { if (ringing.isEmpty()) onDone() }
    BackHandler { } // only checking the items ends the alarm
    val ink = Color(BrandPalette.ON_ALERT)
    Surface(Modifier.fillMaxSize(), color = Color(BrandPalette.ALERT_SIREN), contentColor = ink) {
        Column(
            Modifier.fillMaxSize().safeDrawingPadding().verticalScroll(rememberScrollState()).padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
        ) {
            Text(stringResource(R.string.checklist_alarm_title), style = MaterialTheme.typography.headlineMedium)
            Text(stringResource(R.string.checklist_alarm_body), style = MaterialTheme.typography.bodyLarge)
            ringing.forEach { item ->
                CheckRow(item.name, minuteText(item.minute), checked = false, big = true, ink = ink) {
                    store.update { it.check(item, LocalDateTime.now()) }
                }
            }
        }
    }
}

@Composable
private fun ReminderScreen(onClose: () -> Unit) {
    val context = LocalContext.current
    val store = ChecklistStore.get(context)
    val list by store.state.collectAsState()
    val today = LocalDate.now()
    val items = list.remaining(today)
    val todos = list.openTodos()
    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Column(Modifier.fillMaxSize().safeDrawingPadding().padding(24.dp)) {
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
                val allDone = items.isEmpty() && todos.isEmpty()
                Text(
                    stringResource(if (allDone) R.string.checklist_all_done else R.string.checklist_before_shorts),
                    style = MaterialTheme.typography.headlineMedium,
                    modifier = Modifier.padding(vertical = 16.dp),
                )
                items.forEach { item ->
                    CheckRow(item.name, itemNote(item, list, today), checked = false, big = true) {
                        store.update { it.setItemDone(item.id, LocalDateTime.now(), true) }
                    }
                }
                todos.forEach { todo ->
                    CheckRow(todo.text, dueText(todo, today), checked = false) {
                        store.update { it.setTodoDone(todo.id, true) }
                    }
                }
            }
            Button(onClick = onClose, modifier = Modifier.fillMaxWidth().padding(top = 16.dp)) {
                Text(stringResource(R.string.checklist_close))
            }
        }
    }
}

/** A checkbox row; the whole row is the target. [onLongPress] opens its editor where there is one. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun CheckRow(
    text: String,
    note: String?,
    checked: Boolean,
    big: Boolean = false,
    ink: Color? = null,
    onLongPress: (() -> Unit)? = null,
    onChange: (Boolean) -> Unit,
) {
    val style = if (big) MaterialTheme.typography.titleLarge else MaterialTheme.typography.bodyLarge
    Row(
        Modifier.fillMaxWidth().heightIn(min = if (big) 64.dp else 48.dp)
            .then(
                if (onLongPress == null) Modifier.toggleable(checked, role = Role.Checkbox, onValueChange = onChange)
                else Modifier
                    .combinedClickable(
                        role = Role.Checkbox,
                        onLongClickLabel = stringResource(R.string.edit_title),
                        onLongClick = onLongPress,
                        onClick = { onChange(!checked) },
                    )
                    .semantics { toggleableState = ToggleableState(checked) },
            ),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Checkbox(
            checked = checked,
            onCheckedChange = null,
            colors = if (ink != null) CheckboxDefaults.colors(uncheckedColor = ink) else CheckboxDefaults.colors(),
            modifier = Modifier.padding(end = 16.dp),
        )
        val faded = onLongPress != null && checked
        Text(
            text,
            Modifier.weight(1f),
            style = style,
            color = if (faded) MaterialTheme.colorScheme.onSurfaceVariant else Color.Unspecified,
            textDecoration = if (faded) TextDecoration.LineThrough else null,
        )
        if (note != null) {
            Text(
                note,
                Modifier.padding(start = 8.dp),
                style = MaterialTheme.typography.bodyMedium,
                color = if (ink == null && !big) MaterialTheme.colorScheme.onSurfaceVariant else Color.Unspecified,
            )
        }
    }
}

@Composable
internal fun minuteText(minute: Int): String = stringResource(R.string.checklist_time, minute / 60, minute % 60)

@Composable
internal fun dueText(todo: Todo, today: LocalDate): String? {
    val left = daysLeft(todo.due ?: return null, today)
    val time = todo.minute?.let { minuteText(it) + if (todo.before > 0) " · " + leadText(todo.before) else "" }.orEmpty()
    return when {
        left == 0L -> time.ifEmpty { stringResource(R.string.checklist_dday) }
        left > 0 -> (stringResource(R.string.checklist_days_left, left) + " " + time).trim()
        else -> stringResource(R.string.checklist_days_over, -left)
    }
}
