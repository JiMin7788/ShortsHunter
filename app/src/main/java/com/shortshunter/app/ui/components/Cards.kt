package com.shortshunter.app.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Card
import androidx.compose.material3.CardColors
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.shortshunter.app.R

/**
 * Home "protection" status (04 §1 status first): large shape, `primaryContainer` with a check icon when [active],
 * `errorContainer` with a warning icon when not. Clickable only when [onClick] is non-null.
 */
@Suppress("ModifierParameter") // 04 §5 contract order: listed params first, modifier last
@Composable
fun HeroStatusCard(
    active: Boolean,
    title: String,
    body: String,
    onClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    val colors = if (active) {
        CardDefaults.cardColors(containerColor = scheme.primaryContainer, contentColor = scheme.onPrimaryContainer)
    } else {
        CardDefaults.cardColors(containerColor = scheme.errorContainer, contentColor = scheme.onErrorContainer)
    }
    OptionalClickCard(onClick, colors, MaterialTheme.shapes.large, modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.padding(24.dp),
            horizontalArrangement = Arrangement.spacedBy(16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = if (active) Icons.Filled.CheckCircle else Icons.Filled.Warning,
                contentDescription = null,
                modifier = Modifier.size(40.dp),
            )
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(text = title, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
                Text(text = body, style = MaterialTheme.typography.bodyMedium)
            }
        }
    }
}

/**
 * Permission / setup item: `surfaceContainer` card with a `secondary` check icon when [ok], `errorContainer` card
 * with a warning icon when not. Clickable only when [onClick] is non-null.
 */
@Suppress("ModifierParameter") // 04 §5 contract order: listed params first, modifier last
@Composable
fun StatusCard(
    label: String,
    value: String,
    ok: Boolean,
    onClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    val colors = if (ok) {
        CardDefaults.cardColors(containerColor = scheme.surfaceContainer, contentColor = scheme.onSurface)
    } else {
        CardDefaults.cardColors(containerColor = scheme.errorContainer, contentColor = scheme.onErrorContainer)
    }
    OptionalClickCard(onClick, colors, MaterialTheme.shapes.medium, modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.padding(16.dp),
            horizontalArrangement = Arrangement.spacedBy(16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = if (ok) Icons.Filled.CheckCircle else Icons.Filled.Warning,
                contentDescription = null,
                tint = if (ok) scheme.secondary else scheme.onErrorContainer,
            )
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(text = label, style = MaterialTheme.typography.labelLarge)
                Text(text = value, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

/**
 * One number + label for the stats grid: [value] in `headlineSmall` SemiBold (`secondary` when [positive], 04 §1
 * positive reinforcement), [label] in `labelLarge` / `onSurfaceVariant`, on a `surfaceContainer` card.
 */
@Suppress("ModifierParameter") // 04 §5 contract order: listed params first, modifier last
@Composable
fun StatTile(
    value: String,
    label: String,
    positive: Boolean = false,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    Card(
        modifier = modifier,
        colors = CardDefaults.cardColors(containerColor = scheme.surfaceContainer, contentColor = scheme.onSurface),
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                text = value,
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.SemiBold,
                color = if (positive) scheme.secondary else scheme.onSurface,
            )
            Text(text = label, style = MaterialTheme.typography.labelLarge, color = scheme.onSurfaceVariant)
        }
    }
}

/** Card that is clickable (ripple, button semantics) only when [onClick] is non-null. */
@Composable
private fun OptionalClickCard(
    onClick: (() -> Unit)?,
    colors: CardColors,
    shape: Shape,
    modifier: Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    if (onClick != null) {
        Card(onClick = onClick, modifier = modifier, shape = shape, colors = colors, content = content)
    } else {
        Card(modifier = modifier, shape = shape, colors = colors, content = content)
    }
}

// ---- Previews (sample text from components_preview_* resources, 04 §5) ----

@ThemePreviews
@Composable
private fun HeroStatusCardPreview() {
    val title = stringResource(R.string.components_preview_title)
    val body = stringResource(R.string.components_preview_caption)
    PreviewFrame {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            HeroStatusCard(active = true, title = title, body = body)
            HeroStatusCard(active = false, title = title, body = body, onClick = {})
        }
    }
}

@ThemePreviews
@Composable
private fun StatusCardPreview() {
    val label = stringResource(R.string.components_preview_label)
    val value = stringResource(R.string.components_preview_value)
    PreviewFrame {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            StatusCard(label = label, value = value, ok = true)
            StatusCard(label = label, value = value, ok = false, onClick = {})
        }
    }
}

@ThemePreviews
@Composable
private fun StatTilePreview() {
    val label = stringResource(R.string.components_preview_label)
    PreviewFrame {
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            StatTile(value = formatDuration(95 * 60_000L), label = label, modifier = Modifier.weight(1f))
            StatTile(value = 4.toString(), label = label, positive = true, modifier = Modifier.weight(1f))
        }
    }
}
