package app.pulse.feature.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.RemoveCircleOutline
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import app.pulse.core.designsystem.component.PulseCard
import app.pulse.core.designsystem.component.SectionLabel
import app.pulse.core.designsystem.component.StatusPill
import app.pulse.core.model.HomeMetric
import app.pulse.core.model.MetricGroup
import app.pulse.core.model.MetricSource

internal fun LazyListScope.editMetricSections(state: HomeEditUiState, actions: HomeEditActions) {
    item { SectionLabel(stringResource(R.string.edit_your_metrics)) }
    item {
        PulseCard(modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(vertical = 4.dp)) {
                state.visible.forEachIndexed { index, metric ->
                    VisibleMetricRow(metric, canMoveUp = index > 0, canMoveDown = index < state.visible.lastIndex, actions)
                }
            }
        }
    }
    item { SectionLabel(stringResource(R.string.edit_add_metric)) }
    item {
        Text(
            stringResource(R.string.edit_legend_watch) + "\n" + stringResource(R.string.edit_legend_app),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
    if (state.available.isEmpty()) {
        item { Text(stringResource(R.string.edit_nothing_to_add), style = MaterialTheme.typography.bodyMedium) }
    }
    MetricGroup.entries.forEach { group ->
        val metrics = state.available.filter { it.group == group }
        if (metrics.isNotEmpty()) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    SectionLabel(stringResource(group.labelRes()))
                    PulseCard(modifier = Modifier.fillMaxWidth()) {
                        metrics.forEach { metric -> AvailableMetricRow(metric, actions) }
                    }
                }
            }
        }
    }
}

private fun MetricGroup.labelRes(): Int = when (this) {
    MetricGroup.Activity -> R.string.edit_group_activity
    MetricGroup.Body -> R.string.edit_group_body
    MetricGroup.Fitness -> R.string.edit_group_fitness
}

@Composable
private fun SourcePill(source: MetricSource) {
    StatusPill(
        text = stringResource(if (source == MetricSource.Watch) R.string.edit_source_watch else R.string.edit_source_app),
        containerColor = if (source == MetricSource.Watch) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.tertiaryContainer,
        contentColor = if (source == MetricSource.Watch) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onTertiaryContainer,
    )
}

@Composable
private fun VisibleMetricRow(metric: HomeMetric, canMoveUp: Boolean, canMoveDown: Boolean, actions: HomeEditActions) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(start = 8.dp, end = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(onClick = { actions.onMetricMoved(metric, -1) }, enabled = canMoveUp) {
            Icon(Icons.Filled.ArrowUpward, contentDescription = stringResource(R.string.edit_move_up))
        }
        IconButton(onClick = { actions.onMetricMoved(metric, 1) }, enabled = canMoveDown) {
            Icon(Icons.Filled.ArrowDownward, contentDescription = stringResource(R.string.edit_move_down))
        }
        Text(metric.title(), style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
        SourcePill(metric.source)
        IconButton(onClick = { actions.onMetricRemoved(metric) }) {
            Icon(Icons.Filled.RemoveCircleOutline, contentDescription = stringResource(R.string.edit_remove))
        }
    }
}

@Composable
private fun AvailableMetricRow(metric: HomeMetric, actions: HomeEditActions) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(metric.title(), style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
        SourcePill(metric.source)
        IconButton(onClick = { actions.onMetricAdded(metric) }) {
            Icon(Icons.Filled.Add, contentDescription = stringResource(R.string.edit_add))
        }
    }
}
