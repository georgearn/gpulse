package app.pulse.core.designsystem.component

import app.pulse.core.designsystem.theme.onAccent
import app.pulse.core.designsystem.theme.accent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

class FloatingNavItem(val label: String, val icon: ImageVector, val selected: Boolean, val onClick: () -> Unit)

/**
 * A pill that floats above the screen's bottom edge. The selected destination grows into a filled pill with its label;
 * the others show only their icon (their label is the accessibility description).
 */
@Composable
fun FloatingNavBar(items: List<FloatingNavItem>, modifier: Modifier = Modifier) {
    Surface(
        modifier = modifier.navigationBarsPadding().padding(horizontal = 12.dp, vertical = 10.dp).fillMaxWidth(),
        shape = CircleShape,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        shadowElevation = 8.dp,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Row(
            modifier = Modifier.padding(6.dp).selectableGroup(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            items.forEach { item -> NavPill(item) }
        }
    }
}

@Composable
private fun NavPill(item: FloatingNavItem) {
    val scheme = MaterialTheme.colorScheme
    val container by animateColorAsState(if (item.selected) MaterialTheme.accent else Color.Transparent, label = "pill")
    val content by animateColorAsState(if (item.selected) MaterialTheme.onAccent else scheme.onSurfaceVariant, label = "content")
    Row(
        modifier = Modifier
            .clip(CircleShape)
            .background(container)
            .selectable(selected = item.selected, role = Role.Tab, onClick = item.onClick)
            .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
            .padding(horizontal = if (item.selected) 16.dp else 12.dp)
            .animateContentSize(),
        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(item.icon, contentDescription = if (item.selected) null else item.label, tint = content)
        if (item.selected) {
            Text(item.label, style = MaterialTheme.typography.labelLarge, color = content, maxLines = 1, overflow = TextOverflow.Clip)
        }
    }
}
