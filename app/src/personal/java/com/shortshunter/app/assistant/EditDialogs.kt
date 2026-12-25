package com.shortshunter.app.assistant

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.shortshunter.app.R
import com.shortshunter.app.ui.components.SwitchRow
import com.shortshunter.app.ui.components.TimeRow
import java.time.LocalDate
import java.time.LocalDateTime

/** One line per repeating alarm: name, (time or condition), switch. Pressing it opens the editor. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun AlarmRow(item: DailyItem, list: Checklist, onSwitch: (Boolean) -> Unit, onEdit: () -> Unit) {
    val condition = conditionText(item, list)
    val time = if (item.after != null && condition != null) condition else listOfNotNull(minuteText(item.minute), condition).joinToString(" · ")
    Row(Modifier.fillMaxWidth().heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
        Row(
            Modifier.weight(1f)
                .combinedClickable(
                    onClickLabel = stringResource(R.string.edit_title),
                    onLongClick = onEdit,
                    onClick = onEdit,
                )
                .padding(vertical = 12.dp),
        ) {
            // A long name is shortened, never the time.
            Text(
                item.name,
                Modifier.weight(1f, fill = false),
                style = MaterialTheme.typography.bodyLarge,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(stringResource(R.string.alarm_row, time), style = MaterialTheme.typography.bodyLarge, maxLines = 1)
        }
        Switch(checked = item.enabled, onCheckedChange = onSwitch, modifier = Modifier.padding(start = 8.dp))
    }
}

/** Edits a repeating alarm: name, days and time (or the wait after another item), and how it calls. */
@Composable
internal fun ItemEditDialog(item: DailyItem, onClose: () -> Unit) {
    val store = ChecklistStore.get(LocalContext.current)
    var edited by remember(item.id) { mutableStateOf(item) }
    var preview by remember { mutableIntStateOf(0) }
    EditDialog(
        canSave = edited.name.isNotBlank() && edited.days != 0,
        onSave = { store.update { it.editItem(edited, LocalDateTime.now()) } },
        onDelete = { store.update { it.removeItem(item.id) } },
        onClose = onClose,
    ) {
        NameField(edited.name) { edited = edited.copy(name = it) }
        val after = edited.after
        if (after == null) {
            WeekdayChips(edited.days) { edited = edited.copy(days = it) }
            TimeRow(stringResource(R.string.checklist_alarm_time), edited.minute, { edited = edited.copy(minute = it) })
        } else {
            Hint(stringResource(R.string.alarm_wait))
            MinuteChips(listOf(5, 10, 30, 60, 120), after.delay) { edited = edited.copy(after = after.copy(delay = it)) }
        }
        Hint(stringResource(R.string.checklist_section_alarms))
        Chips(listOf(null) + AlarmMode.entries, edited.call.mode, { stringResource(it?.label ?: R.string.mode_common) }) {
            edited = edited.copy(call = edited.call.copy(mode = it))
        }
        val mode = edited.call.mode ?: store.alarmMode
        val tone = edited.call.tone ?: store.alarmTone
        val pulses = edited.call.pulses.takeIf { it > 0 } ?: store.alarmPulses
        if (mode.sound) ToneRow(tone) { edited = edited.copy(call = edited.call.copy(tone = it)) }
        if (mode.vibrate) PulsesRow(pulses) { edited = edited.copy(call = edited.call.copy(pulses = it)) }
        if (mode.sound || mode.vibrate) PreviewButton { preview++ }
        if (preview > 0) AlarmPreview(preview, mode, tone, pulses) { preview = 0 }
    }
}

/** Edits a to-do: text, date, and an optional alarm with its lead time. */
@Composable
internal fun TodoEditDialog(todo: Todo, onClose: () -> Unit) {
    val store = ChecklistStore.get(LocalContext.current)
    var edited by remember(todo.id) { mutableStateOf(todo) }
    EditDialog(
        canSave = edited.text.isNotBlank(),
        onSave = {
            val new = edited.copy(text = edited.text.trim())
            store.update { l -> l.copy(todos = l.todos.map { if (it.id == new.id) new else it }) }
        },
        onDelete = { store.update { l -> l.copy(todos = l.todos.filter { it.id != todo.id }) } },
        onClose = onClose,
    ) {
        NameField(edited.text) { edited = edited.copy(text = it) }
        val due = edited.due
        SwitchRow(stringResource(R.string.edit_has_date), due != null, { on ->
            edited = if (on) edited.copy(due = LocalDate.now()) else edited.copy(due = null, minute = null)
        })
        if (due != null) {
            DateRow(due) { edited = edited.copy(due = it) }
            val minute = edited.minute
            SwitchRow(stringResource(R.string.alarm_rings), minute != null, { on ->
                edited = edited.copy(minute = if (on) 9 * 60 else null)
            })
            if (minute != null) {
                TimeRow(stringResource(R.string.alarm_event_time), minute, { edited = edited.copy(minute = it) })
                LeadChips(edited.before) { edited = edited.copy(before = it) }
            }
        }
    }
}

@Composable
private fun EditDialog(
    canSave: Boolean,
    onSave: () -> Unit,
    onDelete: () -> Unit,
    onClose: () -> Unit,
    content: @Composable () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text(stringResource(R.string.edit_title)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                content()
            }
        },
        confirmButton = {
            TextButton(enabled = canSave, onClick = {
                onSave()
                onClose()
            }) { Text(stringResource(R.string.edit_save)) }
        },
        dismissButton = {
            Row {
                TextButton(onClick = {
                    onDelete()
                    onClose()
                }) { Text(stringResource(R.string.apps_remove), color = MaterialTheme.colorScheme.error) }
                TextButton(onClick = onClose) { Text(stringResource(android.R.string.cancel)) }
            }
        },
    )
}

@Composable
private fun NameField(name: String, onChange: (String) -> Unit) {
    OutlinedTextField(
        value = name,
        onValueChange = onChange,
        label = { Text(stringResource(R.string.alarm_name)) },
        singleLine = true,
        modifier = Modifier.fillMaxWidth(),
    )
}
