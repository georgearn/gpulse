package app.pulse.feature.home

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.DirectionsWalk
import androidx.compose.material.icons.filled.Stairs
import androidx.compose.material.icons.filled.Straighten
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import app.pulse.core.designsystem.component.ConcentricRings
import app.pulse.core.designsystem.component.ProgressRing
import app.pulse.core.designsystem.component.RingSpec
import app.pulse.core.designsystem.component.PulseCard
import app.pulse.core.designsystem.format.formatDecimal
import app.pulse.core.designsystem.format.formatNumber
import app.pulse.core.model.DailySummary

@Composable
internal fun MovementHero(summary: DailySummary, modifier: Modifier = Modifier) {
    val onContainer = MaterialTheme.colorScheme.onPrimaryContainer
    val rings = listOf(
        MovementRing(
            label = stringResource(R.string.movement_steps),
            value = formatNumber(summary.steps),
            goal = stringResource(R.string.movement_of, formatNumber(summary.stepsGoal)),
            progress = summary.steps / summary.stepsGoal.toFloat(),
            color = MaterialTheme.colorScheme.primary,
            icon = Icons.AutoMirrored.Filled.DirectionsWalk,
        ),
        MovementRing(
            label = stringResource(R.string.movement_distance),
            value = formatDecimal(summary.distanceKm),
            goal = stringResource(R.string.movement_km_of, formatDecimal(summary.distanceGoalKm, 0)),
            progress = (summary.distanceKm / summary.distanceGoalKm).toFloat(),
            color = MaterialTheme.colorScheme.tertiary,
            icon = Icons.Filled.Straighten,
        ),
        MovementRing(
            label = stringResource(R.string.movement_floors),
            value = summary.floors.toString(),
            goal = stringResource(R.string.movement_of, summary.floorsGoal.toString()),
            progress = summary.floors / summary.floorsGoal.toFloat(),
            color = MaterialTheme.colorScheme.secondary,
            icon = Icons.Filled.Stairs,
        ),
    )
    PulseCard(
        modifier = modifier.fillMaxWidth(),
        containerColor = MaterialTheme.colorScheme.primaryContainer,
        contentColor = onContainer,
    ) {
        Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(
                stringResource(R.string.movement_label).uppercase(),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.primary,
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    rings.forEach { ring -> MovementStat(ring) }
                }
                ConcentricRings(
                    rings = rings.map { RingSpec(it.progress, it.color) },
                    trackColor = onContainer.copy(alpha = 0.12f),
                    size = 96.dp,
                    strokeWidth = 9.dp,
                    gap = 3.dp,
                )
            }
            Text(
                stringResource(R.string.movement_steps_left, formatNumber(summary.stepsLeft)),
                style = MaterialTheme.typography.bodyMedium,
            )
        }
    }
}

private data class MovementRing(
    val label: String,
    val value: String,
    val goal: String,
    val progress: Float,
    val color: Color,
    val icon: ImageVector,
)

/** A coloured dot with the metric's icon, its value, and the label with the goal beneath. */
@Composable
private fun MovementStat(ring: MovementRing) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Box(
            modifier = Modifier.size(26.dp).clip(CircleShape).background(ring.color),
            contentAlignment = Alignment.Center,
        ) {
            Icon(ring.icon, contentDescription = null, tint = MaterialTheme.colorScheme.surface, modifier = Modifier.size(15.dp))
        }
        Column {
            Text(ring.value, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.ExtraBold)
            Text("${ring.label} · ${ring.goal}", style = MaterialTheme.typography.labelSmall)
        }
    }
}
