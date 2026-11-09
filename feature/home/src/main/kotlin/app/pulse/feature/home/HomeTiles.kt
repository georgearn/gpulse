package app.pulse.feature.home

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import app.pulse.core.designsystem.component.LineChart
import app.pulse.core.designsystem.component.PulseCard
import app.pulse.core.designsystem.format.TintedIcon
import app.pulse.core.designsystem.format.formatDecimal
import app.pulse.core.designsystem.format.formatDuration
import app.pulse.core.designsystem.format.formatNumber
import app.pulse.core.designsystem.format.formatWeight
import app.pulse.core.designsystem.format.icon
import app.pulse.core.designsystem.format.labelRes
import app.pulse.core.designsystem.format.tint
import app.pulse.core.designsystem.theme.metricColors
import app.pulse.core.model.HealthFeature
import app.pulse.core.model.HealthTopic
import kotlin.math.abs

internal enum class ChipTone { Good, Warn, Bad }

/** A short verdict shown under a tile's figure, such as "Goal met". */
internal class TileChip(val text: String, val tone: ChipTone)

/** One Home tile: the headline figure of a health feature (null text when Garmin has nothing yet), a verdict, and a week of trend. */
internal class HomeTile(
    val topic: HealthTopic,
    val feature: HealthFeature,
    val value: @Composable () -> String?,
    val note: @Composable () -> String?,
    val chip: @Composable () -> TileChip? = { null },
    val series: List<Float?> = emptyList(),
)

private const val TREND_DAYS = 7
private const val STRESS_REST_MAX = 25
private const val STRESS_LOW_MAX = 50
private const val STRESS_MEDIUM_MAX = 75
private const val SLEEP_GOAL_SHARE = 0.95

private fun trendOf(state: HomeUiState, chart: HeroChart): List<Float?> =
    state.charts.firstOrNull { it.chart == chart }?.values?.takeLast(TREND_DAYS).orEmpty()

internal fun tilesOf(state: HomeUiState): List<HomeTile> = HealthFeature.entries.filter { it in state.features }.map { feature ->
    when (feature) {
        HealthFeature.Heart -> HomeTile(HealthTopic.Heart, feature, {
            state.today?.restingHeartRate?.let { stringResource(R.string.home_bpm_value, it) }
        }, { state.today?.let { day -> day.minHeartRate?.let { low -> day.maxHeartRate?.let { high -> "$low - $high" } } } }, series = trendOf(state, HeroChart.Heart))
        HealthFeature.Stress -> HomeTile(HealthTopic.Stress, feature, {
            state.today?.stressAverage?.toString()
        }, { state.today?.stressAverage?.let { stringResource(R.string.home_stress_average) } }, chip = {
            state.today?.stressAverage?.let { level ->
                when {
                    level <= STRESS_REST_MAX -> TileChip(stringResource(R.string.chip_stress_rest), ChipTone.Good)
                    level <= STRESS_LOW_MAX -> TileChip(stringResource(R.string.chip_stress_low), ChipTone.Good)
                    level <= STRESS_MEDIUM_MAX -> TileChip(stringResource(R.string.chip_stress_medium), ChipTone.Warn)
                    else -> TileChip(stringResource(R.string.chip_stress_high), ChipTone.Bad)
                }
            }
        }, series = trendOf(state, HeroChart.Stress))
        HealthFeature.Sleep -> HomeTile(HealthTopic.Sleep, feature, {
            state.sleep?.let { formatDuration(it.totalSeconds) }
        }, { null }, chip = {
            state.sleep?.sleepNeedMinutes?.takeIf { it > 0 }?.let { need ->
                if (state.sleep.totalSeconds >= need * 60 * SLEEP_GOAL_SHARE) TileChip(stringResource(R.string.chip_goal_met), ChipTone.Good) else TileChip(stringResource(R.string.chip_goal_not_met), ChipTone.Warn)
            }
        }, series = trendOf(state, HeroChart.Sleep))
        HealthFeature.Weight -> HomeTile(HealthTopic.Weight, feature, {
            state.weight?.let { formatWeight(it.kg) }
        }, { state.weightChangeKg?.let { stringResource(R.string.home_weight_change, signed(it)) } }, series = trendOf(state, HeroChart.Weight))
        HealthFeature.Hydration -> HomeTile(HealthTopic.Hydration, feature, {
            state.today?.hydrationMl?.takeIf { it > 0 }?.let { stringResource(R.string.home_hydration_amount, formatNumber(it)) }
        }, { state.today?.hydrationGoalMl?.takeIf { it > 0 && (state.today.hydrationMl ?: 0) > 0 }?.let { stringResource(R.string.home_hydration_goal, formatNumber(it)) } }, chip = {
            val drunk = state.today?.hydrationMl
            val goal = state.today?.hydrationGoalMl
            if (drunk != null && drunk > 0 && goal != null && goal > 0) {
                if (drunk >= goal) TileChip(stringResource(R.string.chip_goal_met), ChipTone.Good) else TileChip(stringResource(R.string.chip_goal_not_met), ChipTone.Warn)
            } else {
                null
            }
        }, series = trendOf(state, HeroChart.Hydration))
        HealthFeature.Hrv -> HomeTile(HealthTopic.Hrv, feature, {
            state.hrv?.lastNightAverage?.let { stringResource(R.string.home_hrv_value, it) }
        }, { state.hrv?.status })
        HealthFeature.Breathing -> HomeTile(HealthTopic.Breathing, feature, {
            state.today?.respirationAverage?.let { stringResource(R.string.home_breathing_value, it) }
        }, { state.today?.spo2Average?.let { stringResource(R.string.home_spo2_value, it) } }, series = trendOf(state, HeroChart.Breathing))
        HealthFeature.FitnessAge -> HomeTile(HealthTopic.FitnessAge, feature, {
            state.fitnessAge?.let { stringResource(R.string.home_fitness_age_value, formatDecimal(it.fitnessAge, 1)) }
        }, { state.fitnessAge?.chronologicalAge?.let { stringResource(R.string.home_fitness_age_actual, it) } }, chip = {
            state.fitnessAge?.let { age ->
                val gap = (age.chronologicalAge ?: return@let null) - age.fitnessAge
                if (gap >= 0) TileChip(stringResource(R.string.chip_years_younger, formatDecimal(gap, 1)), ChipTone.Good)
                else TileChip(stringResource(R.string.chip_years_older, formatDecimal(abs(gap), 1)), ChipTone.Warn)
            }
        })
        HealthFeature.BodyBattery -> HomeTile(HealthTopic.BodyBattery, feature, {
            (state.today?.bodyBatteryLatest ?: state.today?.bodyBatteryHigh)?.toString()
        }, {
            state.today?.let { day -> day.bodyBatteryLow?.let { low -> day.bodyBatteryHigh?.let { high -> "$low - $high" } } }
        }, series = trendOf(state, HeroChart.BodyBattery))
        HealthFeature.Nutrition -> HomeTile(HealthTopic.Nutrition, feature, {
            state.nutritionCalories?.takeIf { it > 0 }?.let { stringResource(R.string.home_nutrition_value, it) }
        }, { null })
    }
}

private fun signed(value: Double): String = (if (value > 0) "+" else "") + String.format(java.util.Locale.getDefault(), "%.1f", value)

@Composable
internal fun HomeTileCard(tile: HomeTile, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val tint = tile.feature.tint
    // A wash of the feature's own colour over the card, so tiles can be told apart by colour before they are read.
    val wash = tint.copy(alpha = TILE_WASH).compositeOver(MaterialTheme.colorScheme.surfaceContainerLowest)
    PulseCard(modifier = modifier.fillMaxWidth(), onClick = onClick, containerColor = wash) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TintedIcon(tile.feature.icon, tint, size = 30.dp)
                Text(stringResource(tile.feature.labelRes), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            val value = tile.value()
            Text(value ?: stringResource(R.string.home_no_data), style = if (value == null) MaterialTheme.typography.bodyLarge else MaterialTheme.typography.headlineSmall)
            tile.note()?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
            tile.chip()?.let { ChipView(it) }
            if (tile.series.count { it != null } >= 2) {
                LineChart(tile.series, color = tint, height = 28.dp, showGrid = false)
            }
        }
    }
}

private const val TILE_WASH = 0.08f

@Composable
private fun ChipView(chip: TileChip) {
    val color = when (chip.tone) {
        ChipTone.Good -> MaterialTheme.metricColors.success
        ChipTone.Warn -> MaterialTheme.metricColors.warning
        ChipTone.Bad -> MaterialTheme.colorScheme.error
    }
    Text(
        chip.text,
        style = MaterialTheme.typography.labelSmall,
        color = color,
        modifier = Modifier.background(color.copy(alpha = CHIP_WASH), MaterialTheme.shapes.extraSmall).padding(horizontal = 6.dp, vertical = 2.dp),
    )
}

private const val CHIP_WASH = 0.14f
