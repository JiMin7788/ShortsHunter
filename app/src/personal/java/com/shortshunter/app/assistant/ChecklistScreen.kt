package com.shortshunter.app.assistant

import android.Manifest
import android.annotation.SuppressLint
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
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
import com.shortshunter.app.ui.components.SwitchRow
import java.time.LocalDate
import java.time.LocalDateTime
import java.util.UUID

/** Today tab: progress, one box to add anything, today's entries, later to-dos and alarms. Settings are behind the gear. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ChecklistScreen(resumeTick: Int) {
    val context = LocalContext.current
    val store = remember(context) { ChecklistStore.get(context) }
    val list by store.state.collectAsState()
    val today = remember(resumeTick) { LocalDate.now() }
    var inSettings by rememberSaveable { mutableStateOf(false) }
    if (inSettings) {
        BackHandler { inSettings = false }
        AlarmSettingsScreen(list, resumeTick) { inSettings = false }
        return
    }
    var editing by rememberSaveable { mutableStateOf<String?>(null) }
    list.items.firstOrNull { it.id == editing }?.let { ItemEditDialog(it) { editing = null } }
    list.todos.firstOrNull { it.id == editing }?.let { TodoEditDialog(it) { editing = null } }
    var adding by rememberSaveable { mutableStateOf(false) }
    if (adding) AlarmAddDialog(list) { adding = false }

    val items = list.items.filter { it.isOn(today) }.sortedBy { it.minute }
    val (now, later) = (list.openTodos() + list.todos.filter { it.done }).partition { it.due != null && it.due <= today }
    val clearDone = { store.update { l -> l.copy(todos = l.todos.filter { !it.done }) } }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.app_name)) },
                actions = {
                    IconButton(onClick = { inSettings = true }) {
                        Icon(Icons.Filled.Settings, contentDescription = stringResource(R.string.today_settings))
                    }
                },
            )
        },
    ) { inner ->
        Column(
            Modifier.fillMaxSize().padding(inner).verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            TodayCard(done = items.count { it.isDone(today) } + now.count { it.done }, total = items.size + now.size)
            QuickAdd(store)
            AlarmPermissions(resumeTick)

            if (items.isNotEmpty() || now.isNotEmpty()) {
                Panel(
                    stringResource(R.string.checklist_section_today),
                    action = stringResource(R.string.checklist_clear_done).takeIf { now.any { it.done } },
                    onAction = clearDone,
                ) {
                    items.forEach { item ->
                        val note = itemNote(item, list, today)
                        CheckRow(item.name, note, item.isDone(today), onLongPress = { editing = item.id }) { done ->
                            store.update { it.setItemDone(item.id, LocalDateTime.now(), done) }
                        }
                    }
                    now.forEach { TodoRow(it, today, store) { editing = it.id } }
                }
            }
            if (later.isNotEmpty()) {
                Panel(
                    stringResource(R.string.today_later),
                    action = stringResource(R.string.checklist_clear_done).takeIf { later.any { it.done } },
                    onAction = clearDone,
                ) { later.forEach { TodoRow(it, today, store) { editing = it.id } } }
            }
            Panel(stringResource(R.string.today_repeating), stringResource(R.string.alarm_add), onAction = { adding = true }) {
                NextAlarm(list, resumeTick)
                list.items.sortedBy { it.minute }.forEach { item ->
                    AlarmRow(
                        item = item,
                        list = list,
                        onSwitch = { on ->
                            store.update { l -> l.copy(items = l.items.map { if (it.id == item.id) it.copy(enabled = on) else it }) }
                        },
                        onEdit = { editing = item.id },
                    )
                }
            }
            Hint(stringResource(R.string.edit_hint))
        }
    }
}

@Composable
private fun TodoRow(todo: Todo, today: LocalDate, store: ChecklistStore, onEdit: () -> Unit) {
    val plainToday = todo.due == today && todo.minute == null // the card already says today
    CheckRow(todo.text, if (todo.done || plainToday) null else dueText(todo, today), todo.done, onLongPress = onEdit) { done ->
        store.update { it.setTodoDone(todo.id, done) }
    }
}

/** One box for to-dos and alarms, typed as one would say them, or spoken with the microphone. */
@Composable
private fun QuickAdd(store: ChecklistStore) {
    val context = LocalContext.current
    var text by rememberSaveable { mutableStateOf("") }
    val add = {
        store.update { l ->
            val now = LocalDateTime.now()
            addLines(l, typedLines(text, now), now, keywordsOnly = false) { UUID.randomUUID().toString() }.list
        }
        text = ""
    }
    Column {
        OutlinedTextField(
            value = text,
            onValueChange = { text = it },
            placeholder = { Text(stringResource(R.string.today_add_example)) },
            trailingIcon = {
                if (text.isBlank()) {
                    IconButton(onClick = { context.startActivity(VoiceAddActivity.intent(context)) }) {
                        Icon(
                            painterResource(R.drawable.ic_mic),
                            contentDescription = stringResource(R.string.voice_title),
                            tint = MaterialTheme.colorScheme.primary,
                        )
                    }
                } else {
                    IconButton(onClick = add) {
                        Icon(
                            Icons.AutoMirrored.Filled.Send,
                            contentDescription = stringResource(R.string.checklist_add),
                            tint = MaterialTheme.colorScheme.primary,
                        )
                    }
                }
            },
            maxLines = 5,
            shape = MaterialTheme.shapes.large,
            modifier = Modifier.fillMaxWidth(),
        )
        TextButton(onClick = { context.startActivity(VoiceAddActivity.intent(context, guide = true)) }) {
            Text(stringResource(R.string.guide_title))
        }
    }
}

/** When the next alarm rings, and a warning when the last one did not come up. */
@Composable
private fun NextAlarm(list: Checklist, resumeTick: Int) {
    val store = ChecklistStore.get(LocalContext.current)
    // Read again after every change: update() re-arms the alarm before this recomposes.
    val armedAt = remember(list, resumeTick) { store.armedAt }
    Hint(
        if (armedAt == 0L) stringResource(R.string.checklist_next_none)
        else stringResource(R.string.checklist_next_alarm, formatTime(armedAt)),
    )
    val missed = remember(list, resumeTick) { store.lastShownAt < store.lastRangAt }
    if (missed) {
        Text(
            stringResource(R.string.checklist_last_not_shown),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.error,
        )
    }
}

/** Behind the gear: the common alarm settings, the checklist before Shorts, and the version. */
@Composable
private fun AlarmSettingsScreen(list: Checklist, resumeTick: Int, onBack: () -> Unit) {
    val store = ChecklistStore.get(LocalContext.current)
    Scaffold(topBar = { AppTopBar(title = stringResource(R.string.today_settings), onBack = onBack) }) { inner ->
        Column(
            Modifier.fillMaxSize().padding(inner).verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Panel(stringResource(R.string.mode_section)) {
                var call by remember { mutableStateOf(store.commonCall) }
                Hint(stringResource(R.string.mode_section_caption))
                CallOptions(call) {
                    call = it
                    store.commonCall = it
                }
            }
            Panel(stringResource(R.string.checklist_section_shorts)) {
                SwitchRow(
                    label = stringResource(R.string.checklist_shorts),
                    caption = stringResource(R.string.checklist_shorts_caption),
                    checked = list.showBeforeShorts,
                    onCheckedChange = { on -> store.update { it.copy(showBeforeShorts = on) } },
                )
            }
            Hint(stringResource(R.string.checklist_alarms_caption))
            val rangAt = remember(resumeTick) { store.lastRangAt }
            if (rangAt != 0L) Hint(stringResource(R.string.checklist_last_alarm, formatTime(rangAt)))
            Hint(stringResource(R.string.settings_version, BuildConfig.VERSION_NAME))
        }
    }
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
        Modifier.fillMaxWidth().clip(MaterialTheme.shapes.extraLarge).background(sky).padding(horizontal = 24.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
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
    val appUri = Uri.fromParts("package", context.packageName, null)
    Panel(stringResource(R.string.checklist_permission_needed)) {
        if (!notifications) {
            NavRow(stringResource(R.string.checklist_permission_notifications), onClick = {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    ask.launch(Manifest.permission.POST_NOTIFICATIONS)
                } else {
                    Permissions.open(context, Permissions.appDetailsSettingsIntent(context.packageName))
                }
            })
        }
        if (!fullScreen) {
            NavRow(stringResource(R.string.checklist_permission_full_screen), onClick = {
                Permissions.open(context, Intent(Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT, appUri))
            })
        }
        if (!exact) {
            NavRow(stringResource(R.string.checklist_permission_exact), onClick = {
                Permissions.open(context, Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, appUri))
            })
        }
    }
}

private fun canShowFullScreen(context: Context): Boolean =
    Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE ||
        context.getSystemService(NotificationManager::class.java).canUseFullScreenIntent()
