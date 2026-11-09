package app.pulse.feature.metrics

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.pulse.core.designsystem.component.LineChart
import app.pulse.core.designsystem.component.PulseCard
import app.pulse.core.designsystem.component.ScreenHeader
import app.pulse.core.designsystem.format.formatDecimal
import app.pulse.core.designsystem.format.formatDistance
import app.pulse.core.designsystem.format.formatDuration
import app.pulse.core.designsystem.format.formatNumber
import app.pulse.core.designsystem.format.formatWeight
import app.pulse.core.designsystem.format.icon
import app.pulse.core.designsystem.format.labelRes
import app.pulse.core.model.HealthTopic
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.DirectionsWalk
import androidx.compose.ui.graphics.vector.ImageVector

internal val HealthTopic.titleRes: Int
    get() = feature?.labelRes ?: R.string.topic_activity

internal val HealthTopic.topicIcon: ImageVector
    get() = feature?.icon ?: Icons.Outlined.DirectionsWalk

@Composable
fun HealthRoute(onOpenTopic: (HealthTopic) -> Unit, modifier: Modifier = Modifier) {
    val viewModel: HealthOverviewViewModel = hiltViewModel()
    val state by viewModel.state.collectAsStateWithLifecycle()
    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item { ScreenHeader(stringResource(R.string.health_title)) }
        items(state.topics) { topic -> OverviewRow(topic, state, onClick = { onOpenTopic(topic) }) }
        if (state.topics.size == 1) {
            item {
                Text(stringResource(R.string.overview_no_features), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
private fun OverviewRow(topic: HealthTopic, state: OverviewUiState, onClick: () -> Unit) {
    val recent = state.days.takeLast(SPARK_DAYS)
    val series: List<Float?> = when (topic) {
        HealthTopic.Activity -> recent.map { it.steps?.toFloat() }
        HealthTopic.Heart -> recent.map { it.restingHeartRate?.toFloat() }
        HealthTopic.Stress -> recent.map { it.stressAverage?.toFloat() }
        HealthTopic.Breathing -> recent.map { it.respirationAverage?.toFloat() }
        HealthTopic.Hydration -> recent.map { it.hydrationMl?.toFloat() }
        HealthTopic.Sleep -> state.sleep.takeLast(SPARK_DAYS).map { it.totalSeconds.toFloat() }
        HealthTopic.Hrv -> state.hrv.takeLast(SPARK_DAYS).map { it.lastNightAverage?.toFloat() }
        HealthTopic.Weight -> state.weight.takeLast(SPARK_DAYS).map { it.kg.toFloat() }
        HealthTopic.Nutrition -> state.nutrition.takeLast(SPARK_DAYS).map { it.calories.toFloat() }
        HealthTopic.FitnessAge -> emptyList()
        HealthTopic.BodyBattery -> recent.map { it.bodyBatteryHigh?.toFloat() }
    }
    val latest = latestText(topic, state)
    PulseCard(modifier = Modifier.fillMaxWidth(), onClick = onClick) {
        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            Icon(topic.topicIcon, contentDescription = null, modifier = Modifier.size(24.dp))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(stringResource(topic.titleRes), style = MaterialTheme.typography.titleSmall)
                Text(latest ?: stringResource(R.string.overview_latest_none), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if (series.count { it != null } >= 2) {
                LineChart(series, modifier = Modifier.size(width = 96.dp, height = 40.dp), height = 40.dp, color = MaterialTheme.colorScheme.primary)
            }
        }
    }
}

@Composable
private fun latestText(topic: HealthTopic, state: OverviewUiState): String? {
    val day = state.days.lastOrNull()
    return when (topic) {
        HealthTopic.Activity -> day?.steps?.let { formatNumber(it) + " " + stringResource(R.string.act_steps).lowercase() }
        HealthTopic.Heart -> state.days.lastOrNull { it.restingHeartRate != null }?.restingHeartRate?.let { "$it bpm" }
        HealthTopic.Stress -> state.days.lastOrNull { it.stressAverage != null }?.stressAverage?.toString()
        HealthTopic.Breathing -> state.days.lastOrNull { it.respirationAverage != null }?.respirationAverage?.toString()
        HealthTopic.Hydration -> state.days.lastOrNull { (it.hydrationMl ?: 0) > 0 }?.hydrationMl?.let { stringResource(R.string.hydration_ml, it) }
        HealthTopic.Sleep -> state.sleep.lastOrNull()?.let { formatDuration(it.totalSeconds) }
        HealthTopic.Hrv -> state.hrv.lastOrNull()?.lastNightAverage?.let { stringResource(R.string.hrv_value, it) }
        HealthTopic.Weight -> state.weight.lastOrNull()?.let { formatWeight(it.kg) }
        HealthTopic.Nutrition -> state.nutrition.lastOrNull()?.let { stringResource(R.string.nutrition_item_calories, it.calories) }
        HealthTopic.BodyBattery -> state.days.lastOrNull { it.bodyBatteryHigh != null }?.let { day -> (day.bodyBatteryLatest ?: day.bodyBatteryHigh)?.let { "$it / 100" } }
        HealthTopic.FitnessAge -> state.fitnessAge?.let { stringResource(R.string.years_value, formatDecimal(it.fitnessAge, 1)) }
    }
}

private const val SPARK_DAYS = 14
