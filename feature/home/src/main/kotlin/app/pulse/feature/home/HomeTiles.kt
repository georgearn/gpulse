package app.pulse.feature.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import app.pulse.core.designsystem.component.PulseCard
import app.pulse.core.designsystem.format.formatDecimal
import app.pulse.core.designsystem.format.formatDuration
import app.pulse.core.designsystem.format.formatNumber
import app.pulse.core.designsystem.format.formatWeight
import app.pulse.core.designsystem.format.TintedIcon
import app.pulse.core.designsystem.format.icon
import app.pulse.core.designsystem.format.tint
import app.pulse.core.designsystem.format.labelRes
import app.pulse.core.model.HealthFeature
import app.pulse.core.model.HealthTopic

/** One Home tile: the headline figure of a health feature, or null text when Garmin has nothing for it yet. */
internal class HomeTile(val topic: HealthTopic, val feature: HealthFeature, val value: @Composable () -> String?, val note: @Composable () -> String?)

internal fun tilesOf(state: HomeUiState): List<HomeTile> = HealthFeature.entries.filter { it in state.features }.map { feature ->
    when (feature) {
        HealthFeature.Heart -> HomeTile(HealthTopic.Heart, feature, {
            state.today?.restingHeartRate?.let { stringResource(R.string.home_bpm_value, it) }
        }, { state.today?.let { day -> day.minHeartRate?.let { low -> day.maxHeartRate?.let { high -> "$low - $high" } } } })
        HealthFeature.Stress -> HomeTile(HealthTopic.Stress, feature, {
            state.today?.stressAverage?.toString()
        }, { state.today?.stressAverage?.let { stringResource(R.string.home_stress_average) } })
        HealthFeature.Sleep -> HomeTile(HealthTopic.Sleep, feature, {
            state.sleep?.let { formatDuration(it.totalSeconds) }
        }, { null })
        HealthFeature.Weight -> HomeTile(HealthTopic.Weight, feature, {
            state.weight?.let { formatWeight(it.kg) }
        }, { state.weightChangeKg?.let { stringResource(R.string.home_weight_change, signed(it)) } })
        HealthFeature.Hydration -> HomeTile(HealthTopic.Hydration, feature, {
            state.today?.hydrationMl?.takeIf { it > 0 }?.let { stringResource(R.string.home_hydration_value, it, state.today.hydrationGoalMl ?: 0) }
        }, { null })
        HealthFeature.Hrv -> HomeTile(HealthTopic.Hrv, feature, {
            state.hrv?.lastNightAverage?.let { stringResource(R.string.home_hrv_value, it) }
        }, { state.hrv?.status })
        HealthFeature.Breathing -> HomeTile(HealthTopic.Breathing, feature, {
            state.today?.respirationAverage?.let { stringResource(R.string.home_breathing_value, it) }
        }, { state.today?.spo2Average?.let { stringResource(R.string.home_spo2_value, it) } })
        HealthFeature.FitnessAge -> HomeTile(HealthTopic.FitnessAge, feature, {
            state.fitnessAge?.let { stringResource(R.string.home_fitness_age_value, formatDecimal(it.fitnessAge, 1)) }
        }, { state.fitnessAge?.chronologicalAge?.let { stringResource(R.string.home_fitness_age_actual, it) } })
        HealthFeature.Nutrition -> HomeTile(HealthTopic.Nutrition, feature, {
            state.nutritionCalories?.takeIf { it > 0 }?.let { stringResource(R.string.home_nutrition_value, it) }
        }, { null })
    }
}

private fun signed(value: Double): String = (if (value > 0) "+" else "") + String.format(java.util.Locale.getDefault(), "%.1f", value)

@Composable
internal fun HomeTileCard(tile: HomeTile, onClick: () -> Unit, modifier: Modifier = Modifier) {
    PulseCard(modifier = modifier.fillMaxWidth(), onClick = onClick) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TintedIcon(tile.feature.icon, tile.feature.tint, size = 30.dp)
                Text(stringResource(tile.feature.labelRes), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            val value = tile.value()
            Text(value ?: stringResource(R.string.home_no_data), style = if (value == null) MaterialTheme.typography.bodyLarge else MaterialTheme.typography.headlineSmall)
            tile.note()?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
        }
    }
}
