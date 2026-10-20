package com.shortshunter.app.ui.settings

import android.app.TimePickerDialog
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.shortshunter.app.BuildConfig
import com.shortshunter.app.R
import com.shortshunter.app.alert.AlertConfig
import com.shortshunter.app.settings.AppSettings
import com.shortshunter.app.settings.EmergencyLog
import com.shortshunter.app.settings.EmergencyLogRepository
import com.shortshunter.app.settings.SettingsRepository
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import kotlin.math.roundToInt

private val ENTRY_FORMAT: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm")

/**
 * Settings screen (M08). Edits every [AppSettings] field except `onboardingDone` through
 * [SettingsRepository.update] and shows the emergency-unlock log from [EmergencyLogRepository.entries].
 * The developer section (debug dump) is shown only in debug builds (D7).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val settingsRepo = remember { SettingsRepository.get(context) }
    val logRepo = remember { EmergencyLogRepository.get(context) }
    val settings by settingsRepo.settings.collectAsState(initial = AppSettings())
    val entries by logRepo.entries.collectAsState()
    val scope = rememberCoroutineScope()
    val edit: ((AppSettings) -> AppSettings) -> Unit = { transform ->
        scope.launch { settingsRepo.update(transform) }
    }

    BackHandler(onBack = onBack)

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.settings_title)) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(R.string.settings_back),
                        )
                    }
                },
            )
        },
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            // 1. Detection targets
            SectionHeader(stringResource(R.string.settings_section_targets))
            SwitchRow(
                label = stringResource(R.string.settings_youtube),
                checked = settings.youtubeEnabled,
                onCheckedChange = { v -> edit { it.copy(youtubeEnabled = v) } },
            )
            SwitchRow(
                label = stringResource(R.string.settings_instagram),
                checked = settings.instagramEnabled,
                onCheckedChange = { v -> edit { it.copy(instagramEnabled = v) } },
            )

            // 2. Warning
            SectionHeader(stringResource(R.string.settings_section_warning))
            IntSliderRow(
                label = stringResource(R.string.settings_vibration_count),
                value = settings.vibrationCount,
                range = AppSettings.VIBRATION_RANGE,
                step = 1,
                valueText = { stringResource(R.string.settings_vibration_value, it) },
                onCommit = { v -> edit { it.copy(vibrationCount = v) } },
            )
            IntSliderRow(
                label = stringResource(R.string.settings_warning_delay),
                value = settings.warningDelaySec,
                range = AppSettings.DELAY_RANGE,
                step = 1,
                valueText = { stringResource(R.string.settings_warning_delay_value, it) },
                onCommit = { v -> edit { it.copy(warningDelaySec = v) } },
            )

            // 3. Siren
            SectionHeader(stringResource(R.string.settings_section_siren))
            val volumePercentRange = (AppSettings.VOLUME_RANGE.start * 100).roundToInt()..
                (AppSettings.VOLUME_RANGE.endInclusive * 100).roundToInt()
            IntSliderRow(
                label = stringResource(R.string.settings_volume),
                value = (settings.sirenVolume * 100).roundToInt(),
                range = volumePercentRange,
                step = 10,
                valueText = { stringResource(R.string.settings_volume_value, it) },
                onCommit = { v -> edit { it.copy(sirenVolume = v / 100f) } },
            )
            SwitchRow(
                label = stringResource(R.string.settings_stop_on_exit),
                caption = stringResource(R.string.settings_stop_on_exit_caption),
                checked = settings.stopSirenOnExit,
                onCheckedChange = { v -> edit { it.copy(stopSirenOnExit = v) } },
            )

            // 4. Unlock
            SectionHeader(stringResource(R.string.settings_section_unlock))
            IntSliderRow(
                label = stringResource(R.string.settings_unlock_steps),
                value = settings.unlockSteps,
                range = AppSettings.STEPS_RANGE,
                step = 10,
                valueText = { stringResource(R.string.settings_unlock_steps_value, it) },
                onCommit = { v -> edit { it.copy(unlockSteps = v) } },
                withStepper = true,
            )

            // 5. Sleep mode
            SectionHeader(stringResource(R.string.settings_section_sleep))
            SwitchRow(
                label = stringResource(R.string.settings_sleep_enabled),
                caption = stringResource(R.string.settings_sleep_caption),
                checked = settings.sleepEnabled,
                onCheckedChange = { v -> edit { it.copy(sleepEnabled = v) } },
            )
            TimeRow(
                label = stringResource(R.string.settings_sleep_start),
                minuteOfDay = settings.sleepStartMinute,
                onPicked = { m -> edit { it.copy(sleepStartMinute = m) } },
            )
            TimeRow(
                label = stringResource(R.string.settings_sleep_end),
                minuteOfDay = settings.sleepEndMinute,
                onPicked = { m -> edit { it.copy(sleepEndMinute = m) } },
            )

            // 6. Emergency unlock log
            SectionHeader(stringResource(R.string.settings_section_emergency))
            val zone = ZoneId.systemDefault()
            val nowMs = System.currentTimeMillis()
            val recent = EmergencyLog.prune(entries, nowMs)
            val usedToday = EmergencyLog.countOnDay(recent, nowMs, zone)
            Text(
                text = stringResource(
                    R.string.settings_emergency_today,
                    usedToday,
                    AlertConfig().emergencyDailyLimit,
                ),
                style = MaterialTheme.typography.bodyLarge,
            )
            if (recent.isEmpty()) {
                Text(
                    text = stringResource(R.string.settings_emergency_empty),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            } else {
                recent.sortedDescending().forEach { atMs ->
                    Text(
                        text = ENTRY_FORMAT.format(Instant.ofEpochMilli(atMs).atZone(zone)),
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
            }

            // 7. Developer (debug builds only, D7)
            if (BuildConfig.DEBUG) {
                SectionHeader(stringResource(R.string.settings_section_developer))
                SwitchRow(
                    label = stringResource(R.string.settings_debug_dump),
                    caption = stringResource(R.string.settings_debug_dump_caption),
                    checked = settings.debugDump,
                    onCheckedChange = { v -> edit { it.copy(debugDump = v) } },
                )
            }
            Spacer(Modifier.height(16.dp))
        }
    }
}

@Composable
private fun SectionHeader(text: String) {
    Spacer(Modifier.height(8.dp))
    HorizontalDivider()
    Text(
        text = text,
        style = MaterialTheme.typography.titleMedium,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(top = 8.dp),
    )
}

@Composable
private fun SwitchRow(
    label: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    caption: String? = null,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(text = label, style = MaterialTheme.typography.bodyLarge)
            if (caption != null) {
                Text(
                    text = caption,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

/**
 * Discrete slider over [range] in increments of [step]. The thumb moves locally while dragging;
 * the snapped value is written once via [onCommit] when the drag ends. With [withStepper], tick marks
 * are hidden (too dense) and −/+ buttons beside the value change it by [step] within [range].
 */
@Composable
private fun IntSliderRow(
    label: String,
    value: Int,
    range: IntRange,
    step: Int,
    valueText: @Composable (Int) -> String,
    onCommit: (Int) -> Unit,
    withStepper: Boolean = false,
) {
    var position by remember(value) { mutableFloatStateOf(value.toFloat()) }
    val snapped = snap(position, range, step)
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(text = label, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
            if (withStepper) {
                TextButton(
                    onClick = { onCommit((snapped - step).coerceIn(range)) },
                    enabled = snapped > range.first,
                ) { Text(stringResource(R.string.settings_decrease)) }
            }
            Text(text = valueText(snapped), style = MaterialTheme.typography.bodyLarge)
            if (withStepper) {
                TextButton(
                    onClick = { onCommit((snapped + step).coerceIn(range)) },
                    enabled = snapped < range.last,
                ) { Text(stringResource(R.string.settings_increase)) }
            }
        }
        Slider(
            value = position,
            onValueChange = { position = it },
            valueRange = range.first.toFloat()..range.last.toFloat(),
            steps = ((range.last - range.first) / step - 1).coerceAtLeast(0),
            onValueChangeFinished = { onCommit(snap(position, range, step)) },
            colors = if (withStepper) {
                SliderDefaults.colors(
                    activeTickColor = Color.Transparent,
                    inactiveTickColor = Color.Transparent,
                )
            } else {
                SliderDefaults.colors()
            },
        )
    }
}

private fun snap(position: Float, range: IntRange, step: Int): Int =
    (((position - range.first) / step).roundToInt() * step + range.first).coerceIn(range)

/** Row showing `HH:mm`; tapping opens a 24h [TimePickerDialog]. */
@Composable
private fun TimeRow(label: String, minuteOfDay: Int, onPicked: (Int) -> Unit) {
    val context = LocalContext.current
    val hour = minuteOfDay / 60
    val minute = minuteOfDay % 60
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable {
                TimePickerDialog(
                    context,
                    { _, h, m -> onPicked(h * 60 + m) },
                    hour,
                    minute,
                    true,
                ).show()
            }
            .padding(vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(text = label, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
        Text(
            text = stringResource(R.string.settings_time_format, hour, minute),
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.primary,
        )
    }
}
