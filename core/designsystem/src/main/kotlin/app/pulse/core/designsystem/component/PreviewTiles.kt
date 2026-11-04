package app.pulse.core.designsystem.component

import app.pulse.core.designsystem.theme.onAccent
import app.pulse.core.designsystem.theme.accent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.border
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

class PreviewTile(
    val label: String,
    val selected: Boolean,
    val onSelect: () -> Unit,
    val preview: @Composable BoxScope.() -> Unit,
)

/** Row of equal-width visual choices; the selected one gets an accent frame and a check. */
@Composable
fun PreviewTileRow(tiles: List<PreviewTile>, modifier: Modifier = Modifier, tileHeight: Dp = 84.dp) {
    Row(
        modifier = modifier.fillMaxWidth().selectableGroup(),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        tiles.forEach { tile -> Tile(tile, tileHeight, Modifier.weight(1f)) }
    }
}

@Composable
private fun Tile(tile: PreviewTile, height: Dp, modifier: Modifier) {
    val scheme = MaterialTheme.colorScheme
    val accent = MaterialTheme.accent
    val onAccent = MaterialTheme.onAccent
    val frame = if (tile.selected) BorderStroke(2.dp, accent) else BorderStroke(1.dp, scheme.outlineVariant)
    Column(
        modifier = modifier
            .selectable(selected = tile.selected, role = Role.RadioButton, onClick = tile.onSelect),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(height)
                .clip(MaterialTheme.shapes.medium)
                .border(frame, MaterialTheme.shapes.medium),
        ) {
            tile.preview(this)
            if (tile.selected) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(6.dp)
                        .size(18.dp)
                        .background(accent, MaterialTheme.shapes.extraSmall),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(Icons.Outlined.Check, contentDescription = null, tint = onAccent, modifier = Modifier.size(14.dp))
                }
            }
        }
        Text(
            tile.label,
            style = MaterialTheme.typography.labelLarge,
            color = if (tile.selected) scheme.onSurface else scheme.onSurfaceVariant,
            modifier = Modifier.padding(start = 2.dp),
        )
    }
}
