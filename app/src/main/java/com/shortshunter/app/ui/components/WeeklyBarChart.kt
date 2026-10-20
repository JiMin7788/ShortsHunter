package com.shortshunter.app.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.shortshunter.app.R
import java.time.DayOfWeek
import java.time.format.TextStyle
import kotlin.math.max

/**
 * 7-day bar chart (Canvas). Bars are scaled to the largest of [values] (all zero → only the flat baseline), drawn
 * in `primary`; the last bar is `secondary` when [highlightLast] (04 §2: today with 0 sirens). [labels] are drawn
 * below, and [valueLabels] (optional, e.g. each day's formatted value) above the bars, one per bar slot, in
 * `labelSmall` / `onSurfaceVariant`. Accessibility: the whole chart is one node announcing [contentDescription].
 */
@Composable
fun WeeklyBarChart(
    values: List<Float>,
    labels: List<String>,
    highlightLast: Boolean,
    contentDescription: String,
    modifier: Modifier = Modifier,
    valueLabels: List<String> = emptyList(),
) {
    val scheme = MaterialTheme.colorScheme
    val barColor = scheme.primary
    val lastColor = if (highlightLast) scheme.secondary else scheme.primary
    val baselineColor = scheme.outlineVariant
    val fractions = barFractions(values)
    val description = contentDescription
    Column(modifier.fillMaxWidth().clearAndSetSemantics { this.contentDescription = description }) {
        if (valueLabels.isNotEmpty()) {
            // Bottom-aligned so a value that wraps to two lines still sits right above its bar.
            Row(Modifier.fillMaxWidth().padding(bottom = 4.dp), verticalAlignment = Alignment.Bottom) {
                valueLabels.forEach { value ->
                    Text(
                        text = value,
                        style = MaterialTheme.typography.labelSmall,
                        color = scheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }
        Canvas(Modifier.fillMaxWidth().height(CHART_HEIGHT_DP.dp)) {
            val baseline = 1.dp.toPx()
            val plotHeight = size.height - baseline
            if (fractions.isNotEmpty()) {
                val slot = size.width / fractions.size
                val barWidth = slot * BAR_WIDTH_FRACTION
                val minBar = 2.dp.toPx()
                val radius = CornerRadius(4.dp.toPx())
                fractions.forEachIndexed { i, f ->
                    if (f > 0f) {
                        val h = max(plotHeight * f, minBar)
                        drawRoundRect(
                            color = if (i == fractions.lastIndex) lastColor else barColor,
                            topLeft = Offset(slot * i + (slot - barWidth) / 2f, plotHeight - h),
                            size = Size(barWidth, h),
                            cornerRadius = radius,
                        )
                    }
                }
            }
            drawLine(
                color = baselineColor,
                start = Offset(0f, size.height - baseline / 2f),
                end = Offset(size.width, size.height - baseline / 2f),
                strokeWidth = baseline,
            )
        }
        Row(Modifier.fillMaxWidth().padding(top = 4.dp)) {
            labels.forEach { label ->
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelSmall,
                    color = scheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

/**
 * Bar heights as fractions (0..1) of the largest value. Negative or non-finite values count as 0; when every value
 * is 0 (or the list is empty) all fractions are 0, i.e. a flat baseline.
 */
internal fun barFractions(values: List<Float>): List<Float> {
    val clean = values.map { if (it.isFinite() && it > 0f) it else 0f }
    val top = clean.maxOrNull() ?: 0f
    return if (top <= 0f) clean.map { 0f } else clean.map { it / top }
}

private const val CHART_HEIGHT_DP = 120
private const val BAR_WIDTH_FRACTION = 0.5f

@ThemePreviews
@Composable
private fun WeeklyBarChartPreview() {
    val locale = LocalConfiguration.current.locales[0]
    val minutes = listOf(3f, 5f, 0f, 2f, 70f, 1f, 0.5f)
    PreviewFrame {
        WeeklyBarChart(
            values = minutes,
            labels = DayOfWeek.entries.map { it.getDisplayName(TextStyle.NARROW, locale) },
            highlightLast = true,
            contentDescription = stringResource(R.string.components_preview_chart),
            valueLabels = minutes.map { formatDuration((it * 60_000f).toLong()) },
        )
    }
}
