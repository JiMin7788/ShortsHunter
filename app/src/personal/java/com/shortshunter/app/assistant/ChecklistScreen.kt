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
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.app.NotificationManagerCompat
import com.shortshunter.app.R
import com.shortshunter.app.ui.Permissions
import com.shortshunter.app.ui.components.AppTopBar
import com.shortshunter.app.ui.components.NavRow
import com.shortshunter.app.ui.components.SectionHeader
import com.shortshunter.app.ui.components.SwitchRow
import com.shortshunter.app.ui.components.TimeRow
import java.time.LocalDate
import java.util.UUID

/** Home of the assistant: today's items, one-off to-dos, alarm times and the way to the forwarding settings. */
@Composable
internal fun ChecklistScreen(resumeTick: Int, onOpenForwarding: () -> Unit, onBack: () -> Unit) {
    val context = LocalContext.current
    val store = remember(context) { ChecklistStore.get(context) }
    val list by store.state.collectAsState()
    val today = remember(resumeTick) { LocalDate.now() }
    var newTodos by rememberSaveable { mutableStateOf("") }

    Scaffold(topBar = { AppTopBar(title = stringResource(R.string.assistant_title), onBack = onBack) }) { inner ->
        Column(
            Modifier.fillMaxSize().padding(inner).verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            AlarmPermissions(resumeTick)
            NavRow(label = stringResource(R.string.checklist_open_forwarding), onClick = onOpenForwarding)

            SectionHeader(stringResource(R.string.checklist_section_today))
            list.items.filter { it.enabled }.sortedBy { it.minute }.forEach { item ->
                CheckRow(item.name, minuteText(item.minute), checked = item.isDone(today)) { done ->
                    store.update { it.setItemDone(item.id, today, done) }
                }
            }

            SectionHeader(stringResource(R.string.checklist_section_todos))
            val doneTodos = list.todos.filter { it.done }
            (list.openTodos() + doneTodos).forEach { todo ->
                CheckRow(todo.text, if (todo.done) null else dueText(todo, today), checked = todo.done) { done ->
                    store.update { it.setTodoDone(todo.id, done) }
                }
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
                    val added = parseTodos(newTodos) { UUID.randomUUID().toString() }
                    store.update { it.addTodos(added) }
                    newTodos = ""
                },
            ) { Text(stringResource(R.string.checklist_add)) }

            SectionHeader(stringResource(R.string.checklist_section_alarms))
            Text(
                stringResource(R.string.checklist_alarms_caption),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            list.items.forEach { item ->
                fun edit(change: (DailyItem) -> DailyItem) =
                    store.update { l -> l.copy(items = l.items.map { if (it.id == item.id) change(it) else it }) }
                SwitchRow(label = item.name, checked = item.enabled, onCheckedChange = { on -> edit { it.copy(enabled = on) } })
                if (item.enabled) {
                    TimeRow(
                        label = stringResource(R.string.checklist_alarm_time),
                        minuteOfDay = item.minute,
                        onPicked = { m -> edit { it.copy(minute = m) } },
                    )
                }
            }

            SectionHeader(stringResource(R.string.checklist_section_shorts))
            SwitchRow(
                label = stringResource(R.string.checklist_shorts),
                caption = stringResource(R.string.checklist_shorts_caption),
                checked = list.showBeforeShorts,
                onCheckedChange = { on -> store.update { it.copy(showBeforeShorts = on) } },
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
