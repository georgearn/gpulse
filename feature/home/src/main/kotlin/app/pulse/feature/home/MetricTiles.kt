package app.pulse.feature.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import app.pulse.core.designsystem.component.ProgressRing
import app.pulse.core.designsystem.component.PulseCard
import app.pulse.core.model.DailySummary
import app.pulse.core.model.HeroMode
import app.pulse.core.model.HomeMetric

private val MovementMetrics = setOf(HomeMetric.Steps, HomeMetric.Distance, HomeMetric.Floors)

private val OpensDetail = setOf(
    HomeMetric.Steps,
    HomeMetric.Floors,
    HomeMetric.RestingHeartRate,
    HomeMetric.Stress,
    HomeMetric.BodyBattery,
    HomeMetric.FitnessAge,
    // Manual entries open a small log dialog instead of a detail screen.
    HomeMetric.Weight,
    HomeMetric.Hydration,
)

@Composable
internal fun MetricTileGrid(
    summary: DailySummary,
    heroMode: HeroMode,
    metrics: List<HomeMetric>,
    onOpenMetric: (HomeMetric) -> Unit,
    modifier: Modifier = Modifier,
) {
    val shown = if (heroMode == HeroMode.Movement) metrics.filterNot { it in MovementMetrics } else metrics
    val tiles = shown.map { metric -> metric to tileSpec(metric, summary) }
    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        tiles.chunked(2).forEach { rowTiles ->
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                rowTiles.forEach { (metric, tile) ->
                    val onClick = if (metric in OpensDetail) ({ onOpenMetric(metric) }) else null
                    MetricTile(tile, onClick, Modifier.weight(1f))
                }
                if (rowTiles.size == 1) Spacer(Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun MetricTile(spec: MetricTileSpec, onClick: (() -> Unit)?, modifier: Modifier = Modifier) {
    PulseCard(modifier = modifier.heightIn(min = 150.dp), onClick = onClick) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(spec.icon, contentDescription = null, tint = spec.color, modifier = Modifier.size(18.dp))
                Text(spec.title, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column {
                    Text(spec.value, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.ExtraBold)
                    Text(spec.unit, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                spec.progress?.let { ProgressRing(progress = it, size = 52.dp, strokeWidth = 6.dp, color = spec.color) }
            }
            Text(spec.subtitle, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
