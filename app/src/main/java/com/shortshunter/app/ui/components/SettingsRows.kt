package com.shortshunter.app.ui.components

import android.app.TimePickerDialog
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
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
    val scheme = MaterialTheme.colorScheme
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
                thumbColor = scheme.primary,
                activeTrackColor = scheme.primary,
                inactiveTrackColor = scheme.primaryContainer,
                activeTickColor = if (withStepper) Color.Transparent else scheme.onPrimary,
                inactiveTickColor = if (withStepper) Color.Transparent else scheme.onPrimaryContainer,
            ),
        )
    }
}

/** Snaps a slider [position] to the nearest `range.first + k * step`, clamped to [range]. */
internal fun snapToStep(position: Float, range: IntRange, step: Int): Int =
    (((position - range.first) / step).roundToInt() * step + range.first).coerceIn(range)

/** Number of intermediate slider stops for [range] in increments of [step] (Material `steps`). */
internal fun sliderSteps(range: IntRange, step: Int): Int =
    ((range.last - range.first) / step - 1).coerceAtLeast(0)

/** Row showing [minuteOfDay] as `HH:mm`; tapping opens a 24 h [TimePickerDialog] that reports via [onPicked]. */
@Composable
fun TimeRow(
    label: String,
    minuteOfDay: Int,
    onPicked: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val hour = minuteOfDay / 60
    val minute = minuteOfDay % 60
    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .clickable {
                TimePickerDialog(context, { _, h, m -> onPicked(h * 60 + m) }, hour, minute, true).show()
            }
            .padding(vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(text = label, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
        Text(
            text = stringResource(R.string.components_time_format, hour, minute),
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.primary,
        )
    }
}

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
