package com.shortshunter.app.assistant

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Intent
import android.media.RingtoneManager
import android.net.Uri
import android.util.Log
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.core.content.IntentCompat
import androidx.core.net.toUri
import com.shortshunter.app.R
import com.shortshunter.app.effects.VibrationController
import com.shortshunter.app.settings.SettingsRepository
import com.shortshunter.app.ui.components.IntSliderRow
import com.shortshunter.app.ui.components.NavRow
import com.shortshunter.app.ui.components.TimeRow
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.time.format.TextStyle
import java.util.UUID
import kotlinx.coroutines.delay

/** How the checklist alarm calls: the full screen always comes up. */
enum class AlarmMode(val sound: Boolean, val vibrate: Boolean, @StringRes val label: Int) {
    SOUND_VIBRATE(true, true, R.string.mode_sound_vibrate),
    SOUND(true, false, R.string.mode_sound),
    VIBRATE(false, true, R.string.mode_vibrate),
    SCREEN(false, false, R.string.mode_screen),
}

/** Condition of a repeating item under its name: weekdays, or the item it waits for; null = every day at a time. */
@Composable
internal fun conditionText(item: DailyItem, list: Checklist): String? {
    val first = item.after?.let { a -> list.items.firstOrNull { it.id == a.itemId } }
    if (first != null) return stringResource(R.string.alarm_after, first.name, item.after.delay)
    if (item.days == EVERY_DAY) return null
    return weekdayNames(item.days, LocalConfiguration.current.locales[0])
}

/** Time of today's alarm; for an item still waiting for another one, that condition. */
@Composable
internal fun itemNote(item: DailyItem, list: Checklist, today: LocalDate): String? {
    val minute = list.alarmMinute(item, today) ?: return conditionText(item, list)
    return minuteText(minute)
}

/** [CallOptions] folded to one line that names the current choice. */
@Composable
internal fun CallRow(call: Call, onChange: (Call) -> Unit) {
    ExpandRow(stringResource(R.string.mode_row), stringResource(call.mode.label)) { CallOptions(call, onChange) }
}

/** All settings of an alarm: sound or vibration, sound, volume, vibrations, automatic silence, and a preview. */
@Composable
internal fun CallOptions(call: Call, onChange: (Call) -> Unit) {
    val context = LocalContext.current
    val settings by remember(context) { SettingsRepository.get(context).settings }.collectAsState(initial = null)
    var preview by remember { mutableIntStateOf(0) }
    val volume = if (call.volume > 0) call.volume else ((settings?.sirenVolume ?: 1f) * 100).toInt().coerceIn(10, 100)

    Chips(AlarmMode.entries, call.mode, { stringResource(it.label) }) {
        onChange(call.copy(mode = it))
        preview = 0
    }
    if (call.mode == AlarmMode.SCREEN) Hint(stringResource(R.string.mode_screen_caption))
    if (call.mode.sound) {
        ToneRow(call.tone) { onChange(call.copy(tone = it)) }
        IntSliderRow(
            label = stringResource(R.string.mode_volume),
            value = volume,
            range = 10..100,
            step = 10,
            valueText = { stringResource(R.string.mode_percent, it) },
            onCommit = { onChange(call.copy(volume = it)) },
        )
    }
    if (call.mode.vibrate) PulsesRow(call.pulses) { onChange(call.copy(pulses = it)) }
    if (call.mode.sound || call.mode.vibrate) {
        IntSliderRow(
            label = stringResource(R.string.mode_auto),
            value = call.silenceMin,
            range = 0..60,
            step = 5,
            valueText = { if (it == 0) stringResource(R.string.mode_auto_never) else stringResource(R.string.minutes, it) },
            onCommit = { onChange(call.copy(silenceMin = it)) },
        )
        Hint(stringResource(R.string.mode_auto_caption))
        PreviewButton { preview++ }
    }
    if (preview > 0) AlarmPreview(preview, call, volume / 100f) { preview = 0 }
}

/** Plays the alarm for a few seconds, again after a change; leaving the screen stops it. */
@Composable
private fun AlarmPreview(run: Int, call: Call, volume: Float, onEnd: () -> Unit) {
    val context = LocalContext.current
    val player = remember { TonePlayer(context, withIntro = false) }
    val vibration = remember { VibrationController(context) }
    DisposableEffect(Unit) {
        onDispose {
            player.stop()
            vibration.cancel()
        }
    }
    LaunchedEffect(run, call) {
        player.stop()
        if (call.mode.sound) player.start(call.tone, volume)
        if (call.mode.vibrate) vibration.pulse(call.pulses)
        delay(4_000)
        onEnd()
    }
}

@Composable
private fun PreviewButton(onClick: () -> Unit) {
    TextButton(enabled = !ChecklistAlarmService.running, onClick = onClick) { Text(stringResource(R.string.mode_preview)) }
}

@Composable
private fun PulsesRow(pulses: Int, onChange: (Int) -> Unit) {
    IntSliderRow(
        label = stringResource(R.string.mode_pulses),
        value = pulses,
        range = 1..10,
        step = 1,
        valueText = { stringResource(R.string.mode_times, it) },
        onCommit = onChange,
    )
}

/** The alarm sound; opens the phone's sound picker. The app's siren is offered back while another one is set. */
@Composable
private fun ToneRow(tone: String?, onChange: (String?) -> Unit) {
    val context = LocalContext.current
    val siren = stringResource(R.string.mode_siren)
    val title = remember(tone) {
        tone?.let { runCatching { RingtoneManager.getRingtone(context, it.toUri())?.getTitle(context) }.getOrNull() ?: it }
    }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        val picked = result.data?.let {
            IntentCompat.getParcelableExtra(it, RingtoneManager.EXTRA_RINGTONE_PICKED_URI, Uri::class.java)
        }
        if (result.resultCode == Activity.RESULT_OK && picked != null) onChange(picked.toString())
    }
    NavRow(stringResource(R.string.mode_tone), title ?: siren, onClick = {
        try {
            picker.launch(
                Intent(RingtoneManager.ACTION_RINGTONE_PICKER)
                    .putExtra(RingtoneManager.EXTRA_RINGTONE_TYPE, RingtoneManager.TYPE_ALARM)
                    .putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_SILENT, false)
                    .putExtra(RingtoneManager.EXTRA_RINGTONE_EXISTING_URI, tone?.toUri()),
            )
        } catch (e: ActivityNotFoundException) {
            Log.w("ToneRow", "no sound picker", e)
        }
    })
    if (tone != null) TextButton(onClick = { onChange(null) }) { Text(stringResource(R.string.mode_use_siren)) }
}

private enum class Kind(@StringRes val label: Int) {
    ONCE(R.string.kind_once), REPEAT(R.string.kind_repeat), AFTER(R.string.kind_after)
}

/** Form for the three kinds of alarm: once with a lead time, repeating on weekdays, after another item. */
@Composable
internal fun AlarmAddDialog(list: Checklist, onDone: () -> Unit) {
    val context = LocalContext.current
    var kind by remember { mutableStateOf(Kind.ONCE) }
    var name by remember { mutableStateOf("") }
    var date by remember { mutableStateOf(LocalDate.now()) }
    var minute by remember { mutableIntStateOf((LocalTime.now().hour * 60 + 60).coerceAtMost(LAST_MINUTE)) }
    var lead by remember { mutableIntStateOf(0) }
    var days by remember { mutableIntStateOf(EVERY_DAY) }
    var first by remember { mutableStateOf(list.items.firstOrNull()) }
    var wait by remember { mutableIntStateOf(30) }
    var call by remember { mutableStateOf(ChecklistStore.get(context).commonCall) }
    val kinds = if (list.items.isEmpty()) Kind.entries - Kind.AFTER else Kind.entries

    EditDialog(
        title = stringResource(R.string.alarm_add),
        canSave = name.isNotBlank() && (kind != Kind.REPEAT || days != 0) && (kind != Kind.AFTER || first != null),
        onSave = {
            val id = UUID.randomUUID().toString()
            val text = name.trim()
            ChecklistStore.get(context).update { l ->
                when (kind) {
                    Kind.ONCE -> l.addTodos(listOf(Todo(id, text, date, minute = minute, before = lead)))
                    Kind.REPEAT -> l.copy(items = l.items + DailyItem(id, text, minute, days = days, call = call))
                    Kind.AFTER -> first?.let { f ->
                        val fixed = (f.minute + wait).coerceAtMost(LAST_MINUTE)
                        l.copy(items = l.items + DailyItem(id, text, fixed, days = f.days, after = After(f.id, wait), call = call))
                    } ?: l
                }
            }
        },
        onClose = onDone,
    ) {
        Chips(kinds, kind, { stringResource(it.label) }) { kind = it }
        OutlinedTextField(
            value = name,
            onValueChange = { name = it },
            label = { Text(stringResource(R.string.alarm_name)) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )
        when (kind) {
            Kind.ONCE -> {
                DateRow(date) { date = it }
                TimeRow(stringResource(R.string.alarm_event_time), minute, { minute = it })
                LeadChips(lead) { lead = it }
            }
            Kind.REPEAT -> {
                WeekdayChips(days) { days = it }
                TimeRow(stringResource(R.string.checklist_alarm_time), minute, { minute = it })
            }
            Kind.AFTER -> {
                Hint(stringResource(R.string.alarm_first))
                Chips(list.items, first, { it.name }) { first = it }
                Hint(stringResource(R.string.alarm_wait))
                MinuteChips(listOf(5, 10, 30, 60, 120), wait) { wait = it }
            }
        }
        if (kind != Kind.ONCE) CallRow(call) { call = it }
    }
}

/** Seven equal buttons on one line, whatever the width. */
@Composable
internal fun WeekdayChips(days: Int, onChange: (Int) -> Unit) {
    val locale = LocalConfiguration.current.locales[0]
    val colors = MaterialTheme.colorScheme
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        DayOfWeek.entries.forEach { day ->
            val bit = 1 shl (day.value - 1)
            val on = days and bit != 0
            Box(
                Modifier.weight(1f).heightIn(min = 48.dp).clip(MaterialTheme.shapes.small)
                    .background(if (on) colors.primaryContainer else colors.surfaceContainerLow)
                    .toggleable(on, role = Role.Checkbox) { onChange(days xor bit) },
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    day.getDisplayName(TextStyle.SHORT, locale),
                    style = MaterialTheme.typography.labelLarge,
                    color = if (on) colors.onPrimaryContainer else colors.onSurfaceVariant,
                    maxLines = 1,
                )
            }
        }
    }
}

/** Minutes to choose from; a [selected] value set elsewhere (voice, Duet) is offered too. */
@Composable
internal fun MinuteChips(options: List<Int>, selected: Int, onSelect: (Int) -> Unit) =
    Chips((options + selected).distinct().sorted(), selected, { stringResource(R.string.minutes, it) }, onSelect)

@Composable
internal fun LeadChips(selected: Int, onSelect: (Int) -> Unit) {
    Hint(stringResource(R.string.alarm_lead))
    Chips((listOf(0, 10, 30, 60, 120) + selected).distinct().sorted(), selected, { leadText(it) }, onSelect)
}

@Composable
internal fun leadText(minutes: Int): String =
    if (minutes == 0) stringResource(R.string.alarm_on_time) else stringResource(R.string.alarm_before, minutes)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun DateRow(date: LocalDate, onPicked: (LocalDate) -> Unit) {
    var picking by remember { mutableStateOf(false) }
    val shown = date.format(DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM))
    NavRow(stringResource(R.string.alarm_date), shown, onClick = { picking = true })
    if (!picking) return
    // The picker works in UTC days.
    val state = rememberDatePickerState(date.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli())
    DatePickerDialog(
        onDismissRequest = { picking = false },
        confirmButton = {
            TextButton(onClick = {
                state.selectedDateMillis?.let { onPicked(Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate()) }
                picking = false
            }) { Text(stringResource(android.R.string.ok)) }
        },
        dismissButton = {
            TextButton(onClick = { picking = false }) { Text(stringResource(android.R.string.cancel)) }
        },
    ) { DatePicker(state) }
}

/** Brand color for the chosen chip; Material's default is this scheme's success green. */
@Composable
private fun chipColors() = FilterChipDefaults.filterChipColors(
    selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
    selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer,
)

/** One choice out of [options]. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun <T> Chips(options: List<T>, selected: T?, label: @Composable (T) -> String, onSelect: (T) -> Unit) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        options.forEach { option ->
            FilterChip(selected = option == selected, onClick = { onSelect(option) }, label = { Text(label(option)) }, colors = chipColors())
        }
    }
}

@Composable
internal fun Hint(text: String) {
    Text(text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
}
