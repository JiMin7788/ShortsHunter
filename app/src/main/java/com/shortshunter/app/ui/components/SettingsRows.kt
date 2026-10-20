package com.shortshunter.app.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.shortshunter.app.R
import kotlin.math.roundToInt

/** Settings/Stats section title: divider, then [text] in `titleMedium` + `primary`. */
@Composable
fun SectionHeader(text: String, modifier: Modifier = Modifier) {
    Column(modifier.fillMaxWidth().padding(top = 8.dp)) {
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        Text(
            text = text,
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.padding(top = 12.dp, bottom = 4.dp).semantics { heading() },
        )
    }
}

/**
 * Boolean setting. The whole row (label, optional [caption], switch) is one toggle target that calls
 * [onCheckedChange] with the new value.
 */
@Suppress("ModifierParameter") // 04 §5 contract order: listed params first, modifier last
@Composable
fun SwitchRow(
    label: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    caption: String? = null,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .toggleable(value = checked, role = Role.Switch, onValueChange = onCheckedChange)
            .padding(vertical = 4.dp),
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
        Switch(
            checked = checked,
            onCheckedChange = null, // the row handles the toggle (one target, one announcement)
            colors = SwitchDefaults.colors(uncheckedTrackColor = MaterialTheme.colorScheme.surfaceVariant),
        )
    }
}

/**
 * Numeric setting: discrete slider over [range] in increments of [step]. The thumb moves locally while dragging;
 * the snapped value is written once via [onCommit] when the drag ends. With [withStepper], tick marks are hidden
 * (too dense) and −/+ buttons beside the value commit `value ∓ step` within [range]. Accessibility: the slider is
 * announced as [label] with the formatted value as its state (not a percent of the range).
 *
 * @param valueText formats the (snapped) value shown next to the label, e.g. a string resource.
 */
@Suppress("ModifierParameter") // 04 §5 contract order: listed params first, modifier last
@Composable
fun IntSliderRow(
    label: String,
    value: Int,
    range: IntRange,
    step: Int,
    valueText: @Composable (Int) -> String,
    onCommit: (Int) -> Unit,
    withStepper: Boolean = false,
    modifier: Modifier = Modifier,
) {
    var position by remember(value) { mutableFloatStateOf(value.toFloat()) }
    val snapped = snapToStep(position, range, step)
    val shownValue = valueText(snapped) // composable: computed here, reused by the value text and the slider semantics
    val palette = sliderPalette(MaterialTheme.colorScheme, showTicks = !withStepper)
    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(text = label, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
            if (withStepper) {
                val description = stringResource(R.string.components_decrease_description)
                TextButton(
                    onClick = { onCommit((snapped - step).coerceIn(range)) },
                    enabled = snapped > range.first,
                    modifier = Modifier.semantics { contentDescription = description },
                ) { Text(stringResource(R.string.components_decrease)) }
            }
            Text(text = shownValue, style = MaterialTheme.typography.bodyLarge)
            if (withStepper) {
                val description = stringResource(R.string.components_increase_description)
                TextButton(
                    onClick = { onCommit((snapped + step).coerceIn(range)) },
                    enabled = snapped < range.last,
                    modifier = Modifier.semantics { contentDescription = description },
                ) { Text(stringResource(R.string.components_increase)) }
            }
        }
        Slider(
            value = position,
            onValueChange = { position = it },
            valueRange = range.first.toFloat()..range.last.toFloat(),
            steps = sliderSteps(range, step),
            onValueChangeFinished = { onCommit(snapToStep(position, range, step)) },
            modifier = Modifier.semantics {
                contentDescription = label
                stateDescription = shownValue
            },
            colors = SliderDefaults.colors(
                thumbColor = palette.thumb,
                activeTrackColor = palette.activeTrack,
                inactiveTrackColor = palette.inactiveTrack,
                activeTickColor = palette.activeTick,
                inactiveTickColor = palette.inactiveTick,
            ),
        )
    }
}

/** Slider colors picked from the brand scheme (see [sliderPalette]). */
internal data class SliderPalette(
    val thumb: Color,
    val activeTrack: Color,
    val inactiveTrack: Color,
    val activeTick: Color,
    val inactiveTick: Color,
)

/**
 * U1: the filled part is `primary`, the empty part the neutral `surfaceVariant` (also the Switch "off" track), never
 * Material's default `secondaryContainer` (the green success container in this scheme) nor `primaryContainer` (in
 * dark mode a saturated indigo darker than the pale `primary`, which made an empty slider read as full). Ticks are
 * `onPrimary` on the filled part and `onSurfaceVariant` on the empty part; [showTicks] false (stepper rows: too
 * dense) hides them. Every pair is at least 3:1 in both schemes (SliderPaletteTest).
 */
internal fun sliderPalette(scheme: ColorScheme, showTicks: Boolean): SliderPalette = SliderPalette(
    thumb = scheme.primary,
    activeTrack = scheme.primary,
    inactiveTrack = scheme.surfaceVariant,
    activeTick = if (showTicks) scheme.onPrimary else Color.Transparent,
    inactiveTick = if (showTicks) scheme.onSurfaceVariant else Color.Transparent,
)

/** Snaps a slider [position] to the nearest `range.first + k * step`, clamped to [range]. */
internal fun snapToStep(position: Float, range: IntRange, step: Int): Int =
    (((position - range.first) / step).roundToInt() * step + range.first).coerceIn(range)

/** Number of intermediate slider stops for [range] in increments of [step] (Material `steps`). */
internal fun sliderSteps(range: IntRange, step: Int): Int =
    ((range.last - range.first) / step - 1).coerceAtLeast(0)

/**
 * Row showing [minuteOfDay] as `HH:mm`; tapping opens a Material 3 24 h time picker dialog (titled [label]) that
 * reports the picked minute of day via [onPicked] on OK; Cancel, back or a tap outside leave it unchanged.
 */
@Composable
fun TimeRow(
    label: String,
    minuteOfDay: Int,
    onPicked: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    var picking by rememberSaveable { mutableStateOf(false) }
    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .clickable { picking = true }
            .padding(vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(text = label, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
        Text(
            text = stringResource(R.string.components_time_format, minuteOfDay / 60, minuteOfDay % 60),
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.primary,
        )
    }
    if (picking) {
        TimePickerDialog(
            title = label,
            initialMinuteOfDay = minuteOfDay,
            onConfirm = { picked ->
                picking = false
                onPicked(picked)
            },
            onDismiss = { picking = false },
        )
    }
}

/**
 * U5: Material 3 time picker (clock dial, 24 h, brand colors from the theme) in a dialog container per 04: `large`
 * shape, `surfaceContainerHigh` (04 §2 dialogs), title and Cancel / OK text buttons. Scrolls when the window is too
 * short (landscape picker layout on small phones).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TimePickerDialog(
    title: String,
    initialMinuteOfDay: Int,
    onConfirm: (Int) -> Unit,
    onDismiss: () -> Unit,
) {
    val state = rememberTimePickerState(
        initialHour = initialMinuteOfDay / 60,
        initialMinute = initialMinuteOfDay % 60,
        is24Hour = true,
    )
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(
            shape = MaterialTheme.shapes.large,
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            modifier = Modifier.padding(16.dp),
        ) {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()).padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.align(Alignment.Start).padding(bottom = 20.dp),
                )
                TimePicker(state = state)
                Row(
                    modifier = Modifier.align(Alignment.End),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    TextButton(onClick = onDismiss) { Text(stringResource(R.string.components_time_cancel)) }
                    TextButton(onClick = { onConfirm(minuteOfDay(state.hour, state.minute)) }) {
                        Text(stringResource(R.string.components_time_ok))
                    }
                }
            }
        }
    }
}

/** Minute of day (0..1439) for a picked 24 h [hour] and [minute]. */
internal fun minuteOfDay(hour: Int, minute: Int): Int = hour * 60 + minute

/**
 * Row that opens another screen or a system setting: [label], optional current [value], trailing chevron.
 * The whole row is the click target.
 */
@Suppress("ModifierParameter") // 04 §5 contract order: listed params first, modifier last
@Composable
fun NavRow(
    label: String,
    value: String? = null,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .clickable(onClick = onClick)
            .padding(vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(text = label, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
        if (value != null) {
            Text(
                text = value,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(start = 8.dp),
            )
        }
        Icon(
            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

// ---- Previews (sample text from components_preview_* resources, 04 §5) ----

@ThemePreviews
@Composable
private fun SectionHeaderPreview() {
    PreviewFrame { SectionHeader(text = stringResource(R.string.components_preview_title)) }
}

@ThemePreviews
@Composable
private fun SwitchRowPreview() {
    PreviewFrame {
        SwitchRow(
            label = stringResource(R.string.components_preview_label),
            checked = true,
            onCheckedChange = {},
            caption = stringResource(R.string.components_preview_caption),
        )
    }
}

@ThemePreviews
@Composable
private fun IntSliderRowPreview() {
    PreviewFrame {
        IntSliderRow(
            label = stringResource(R.string.components_preview_label),
            value = 100,
            range = 10..1000,
            step = 10,
            valueText = { it.toString() },
            onCommit = {},
            withStepper = true,
        )
    }
}

@ThemePreviews
@Composable
private fun TimeRowPreview() {
    PreviewFrame {
        TimeRow(label = stringResource(R.string.components_preview_label), minuteOfDay = 23 * 60, onPicked = {})
    }
}

@ThemePreviews
@Composable
private fun NavRowPreview() {
    PreviewFrame {
        NavRow(
            label = stringResource(R.string.components_preview_label),
            value = stringResource(R.string.components_preview_value),
            onClick = {},
        )
    }
}
