package com.shortshunter.app.ui.stats

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.shortshunter.app.ui.components.StatTile

/** One [StatTile] of a [StatTileGrid]. */
internal data class TileSpec(val value: String, val label: String, val positive: Boolean = false)

/**
 * [StatTile]s two per row with 12 dp gaps (04 §4); tiles in a row share the height of the tallest one, and an odd
 * last tile keeps half the width. Used by Home ("Today") and Stats (7-day totals, streak).
 */
@Composable
internal fun StatTileGrid(tiles: List<TileSpec>, modifier: Modifier = Modifier) {
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        tiles.chunked(2).forEach { row ->
            Row(
                Modifier.fillMaxWidth().height(IntrinsicSize.Min),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                row.forEach { tile ->
                    StatTile(
                        value = tile.value,
                        label = tile.label,
                        positive = tile.positive,
                        modifier = Modifier.weight(1f).fillMaxHeight(),
                    )
                }
                if (row.size == 1) Spacer(Modifier.weight(1f))
            }
        }
    }
}
