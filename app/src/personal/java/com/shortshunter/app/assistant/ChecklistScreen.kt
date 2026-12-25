package com.shortshunter.app.assistant

import android.Manifest
import android.annotation.SuppressLint
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.app.NotificationManagerCompat
import com.shortshunter.app.BuildConfig
import com.shortshunter.app.R
import com.shortshunter.app.ui.Permissions
import com.shortshunter.app.ui.components.AppTopBar
import com.shortshunter.app.ui.components.NavRow
import com.shortshunter.app.ui.components.SectionHeader
import com.shortshunter.app.ui.components.SwitchRow
import com.shortshunter.app.ui.components.TimeRow
import java.time.LocalDate
import java.time.LocalDateTime
import java.util.UUID

/** Today tab: progress, today's items, one-off to-dos and alarm times. */
@Composable
internal fun ChecklistScreen(resumeTick: Int) {
    val context = LocalContext.current
    val store = remember(context) { ChecklistStore.get(context) }
    val list by store.state.collectAsState()
    val today = remember(resumeTick) { LocalDate.now() }
    var newTodos by rememberSaveable { mutableStateOf("") }

    Scaffold(topBar = { AppTopBar(title = stringResource(R.string.app_name)) }) { inner ->
        Column(
            Modifier.fillMaxSize().padding(inner).verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            val active = list.items.filter { it.isOn(today) }
            TodayCard(done = active.count { it.isDone(today) }, total = active.size)
            FilledTonalButton(
                onClick = { context.startActivity(VoiceAddActivity.intent(context)) },
                modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
            ) {
                Icon(painterResource(R.drawable.ic_mic), contentDescription = null, Modifier.padding(end = 8.dp))
                Text(stringResource(R.string.voice_title))
            }
            TextButton(onClick = { context.startActivity(VoiceAddActivity.intent(context, guide = true)) }) {
                Text(stringResource(R.string.guide_title))
            }
            var adding by rememberSaveable { mutableStateOf(false) }
            OutlinedButton(onClick = { adding = !adding }, modifier = Modifier.fillMaxWidth()) {
                Text(stringResource(if (adding) R.string.checklist_close else R.string.alarm_add))
            }
            if (adding) AlarmEditor(list) { adding = false }
            AlarmPermissions(resumeTick)

            SectionHeader(stringResource(R.string.checklist_section_today))
            active.sortedBy { it.minute }.forEach { item ->
                CheckRow(item.name, itemNote(item, list, today), checked = item.isDone(today)) { done ->
                    store.update { it.setItemDone(item.id, LocalDateTime.now(), done) }
                }
            }

            SectionHeader(stringResource(R.string.checklist_section_todos))
            val doneTodos = list.todos.filter { it.done }
            (list.openTodos() + doneTodos).forEach { todo ->
                CheckRow(todo.text, if (todo.done) null else dueText(todo, today), checked = todo.done) { done ->
                    store.update { it.setTodoDone(todo.id, done) }
                }
                if (!todo.done && todo.alarmAt != null) TodoAlarmRow(todo, store)
            }
            if (doneTodos.isNotEmpty()) {
                TextButton(onClick = { store.update { l -> l.copy(todos = l.todos.filter { !it.done }) } }) {
                    Text(stringResource(R.string.checklist_clear_done))
                }
            }
            OutlinedTextField(
                value = newTodos,
                onValueChange = { newTodos = it },
                label = { Text(stringResource(R.string.checklist_add_label)) },
                supportingText = { Text(stringResource(R.string.checklist_add_hint)) },
                minLines = 2,
                modifier = Modifier.fillMaxWidth(),
            )
            Button(
                enabled = newTodos.isNotBlank(),
                onClick = {
                    store.update { l ->
                        addLines(l, newTodos, keywordsOnly = false) { UUID.randomUUID().toString() }.list
                    }
                    newTodos = ""
                },
            ) { Text(stringResource(R.string.checklist_add)) }

            SectionHeader(stringResource(R.string.checklist_section_alarms))
            Text(
                stringResource(R.string.checklist_alarms_caption),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            // Read again after every change: update() re-arms the alarm before this recomposes.
            val armedAt = remember(list, resumeTick) { store.armedAt }
            AlarmNote(
                if (armedAt == 0L) stringResource(R.string.checklist_next_none)
                else stringResource(R.string.checklist_next_alarm, formatTime(armedAt)),
            )
            val rangAt = remember(list, resumeTick) { store.lastRangAt }
            if (rangAt != 0L) {
                val shown = remember(list, resumeTick) { store.lastShownAt } >= rangAt
                AlarmNote(stringResource(R.string.checklist_last_alarm, formatTime(rangAt)))
                if (!shown) AlarmNote(stringResource(R.string.checklist_last_not_shown))
            }
            list.items.forEach { item ->
                fun edit(change: (DailyItem) -> DailyItem) =
                    store.update { l -> l.copy(items = l.items.map { if (it.id == item.id) change(it) else it }) }
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    SwitchRow(
                        label = item.name,
                        caption = conditionText(item, list),
                        checked = item.enabled,
                        onCheckedChange = { on -> edit { it.copy(enabled = on) } },
                        modifier = Modifier.weight(1f),
                    )
                    TextButton(onClick = { store.update { l -> l.removeItem(item.id) } }) {
                        Text(stringResource(R.string.apps_remove))
                    }
                }
                if (item.enabled && item.after == null) {
                    TimeRow(
                        label = stringResource(R.string.checklist_alarm_time),
                        minuteOfDay = item.minute,
                        onPicked = { m -> edit { it.copy(minute = m) } },
                    )
                }
            }

            AlarmModeSection()

            SectionHeader(stringResource(R.string.checklist_section_shorts))
            SwitchRow(
                label = stringResource(R.string.checklist_shorts),
                caption = stringResource(R.string.checklist_shorts_caption),
                checked = list.showBeforeShorts,
                onCheckedChange = { on -> store.update { it.copy(showBeforeShorts = on) } },
            )
            Text(
                stringResource(R.string.settings_version, BuildConfig.VERSION_NAME),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(vertical = 16.dp),
            )
        }
    }
}

/** Lead time of a to-do's alarm; tapping goes through the usual ones. */
@Composable
private fun TodoAlarmRow(todo: Todo, store: ChecklistStore) {
    val leads = listOf(0, 10, 30, 60, 120)
    NavRow(stringResource(R.string.alarm_rings), leadText(todo.before), onClick = {
        val next = leads.firstOrNull { it > todo.before } ?: 0
        store.update { l -> l.copy(todos = l.todos.map { if (it.id == todo.id) it.copy(before = next) else it }) }
    })
}

@Composable
private fun AlarmNote(text: String) {
    Text(text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.primary)
}

/** Today's progress on the icon's sunrise gradient. */
@Composable
private fun TodayCard(done: Int, total: Int) {
    val ink = colorResource(R.color.hero_ink)
    val sky = Brush.linearGradient(listOf(colorResource(R.color.hero_start), colorResource(R.color.hero_end)))
    val title = when {
        total == 0 -> R.string.hero_rest
        done == 0 -> R.string.hero_start
        done < total -> R.string.hero_going
        else -> R.string.hero_done
    }
    Column(
        Modifier.fillMaxWidth().clip(MaterialTheme.shapes.extraLarge).background(sky).padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(stringResource(title), color = ink, style = MaterialTheme.typography.headlineSmall)
        if (total > 0) {
            Text(stringResource(R.string.hero_progress, done, total), color = ink)
            LinearProgressIndicator(
                progress = { done.toFloat() / total },
                color = colorResource(R.color.hero_halo),
                trackColor = ink.copy(alpha = 0.3f),
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

/** A row for each permission the alarm still lacks; nothing when all are granted. */
@SuppressLint("InlinedApi") // the settings actions are used only on the API levels that have them
@Composable
private fun AlarmPermissions(resumeTick: Int) {
    val context = LocalContext.current
    var asked by remember { mutableIntStateOf(0) }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        asked++
        if (!granted) {
            // Denied before: the system no longer shows the dialog, so open the notification settings.
            Permissions.open(
                context,
                Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName),
            )
        }
    }
    val notifications = remember(resumeTick, asked) { NotificationManagerCompat.from(context).areNotificationsEnabled() }
    val fullScreen = remember(resumeTick) { canShowFullScreen(context) }
    val exact = remember(resumeTick) { ChecklistAlarms.canSchedule(context) }
    if (notifications && fullScreen && exact) return
    val needed = stringResource(R.string.checklist_permission_needed)
    val appUri = Uri.fromParts("package", context.packageName, null)
    if (!notifications) {
        NavRow(stringResource(R.string.checklist_permission_notifications), needed, onClick = {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                ask.launch(Manifest.permission.POST_NOTIFICATIONS)
            } else {
                Permissions.open(context, Permissions.appDetailsSettingsIntent(context.packageName))
            }
        })
    }
    if (!fullScreen) {
        NavRow(stringResource(R.string.checklist_permission_full_screen), needed, onClick = {
            Permissions.open(context, Intent(Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT, appUri))
        })
    }
    if (!exact) {
        NavRow(stringResource(R.string.checklist_permission_exact), needed, onClick = {
            Permissions.open(context, Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, appUri))
        })
    }
}

private fun canShowFullScreen(context: Context): Boolean =
    Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE ||
        context.getSystemService(NotificationManager::class.java).canUseFullScreenIntent()
