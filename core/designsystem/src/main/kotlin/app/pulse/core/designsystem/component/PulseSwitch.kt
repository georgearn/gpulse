package app.pulse.core.designsystem.component

import app.pulse.core.designsystem.theme.onAccent
import app.pulse.core.designsystem.theme.accent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp

/**
 * Squared slot-and-slider switch. Purely visual: the parent row owns the toggle semantics.
 */
@Composable
fun PulseSwitch(checked: Boolean, modifier: Modifier = Modifier) {
    val scheme = MaterialTheme.colorScheme
    val accent = MaterialTheme.accent
    val onAccent = MaterialTheme.onAccent
    val track by animateColorAsState(if (checked) accent else scheme.surfaceContainerHigh, tween(150), label = "track")
    val thumb by animateColorAsState(if (checked) onAccent else scheme.outline, tween(150), label = "thumb")
    val travel by animateDpAsState(if (checked) 22.dp else 0.dp, tween(150), label = "travel")
    val shape = MaterialTheme.shapes.medium
    Box(
        modifier = modifier
            .size(width = 52.dp, height = 30.dp)
            .clip(shape)
            .background(track)
            .border(BorderStroke(1.dp, if (checked) accent else scheme.outline), shape)
            .padding(3.dp),
        contentAlignment = Alignment.CenterStart,
    ) {
        Box(
            Modifier
                .offset(x = travel)
                .size(width = 20.dp, height = 22.dp)
                .clip(MaterialTheme.shapes.small)
                .background(thumb),
        )
    }
}
