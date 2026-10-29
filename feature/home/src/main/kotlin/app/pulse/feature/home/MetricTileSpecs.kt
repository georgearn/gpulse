package app.pulse.feature.home

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.DirectionsWalk
import app.pulse.core.model.StressBand
import app.pulse.core.model.StressDay
import androidx.compose.material.icons.outlined.Air
import androidx.compose.material.icons.outlined.BatteryChargingFull
import androidx.compose.material.icons.outlined.Bolt
import androidx.compose.material.icons.outlined.MonitorWeight
import androidx.compose.material.icons.outlined.Opacity
import androidx.compose.material.icons.outlined.Speed
import androidx.compose.material.icons.outlined.WaterDrop
import androidx.compose.material.icons.outlined.Favorite
import androidx.compose.material.icons.outlined.Insights
import androidx.compose.material.icons.outlined.LocalFireDepartment
import androidx.compose.material.icons.outlined.SelfImprovement
import androidx.compose.material.icons.outlined.Stairs
import androidx.compose.material.icons.outlined.Straighten
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import app.pulse.core.designsystem.format.formatDecimal
import app.pulse.core.designsystem.format.formatNumber
import app.pulse.core.designsystem.theme.metricColors
import app.pulse.core.model.DailySummary
import app.pulse.core.model.HomeMetric
import kotlin.math.abs
import app.pulse.core.designsystem.R as DesignR

internal data class MetricTileSpec(
    val title: String,
    val icon: ImageVector,
    val color: Color,
    val value: String,
    val unit: String,
    val subtitle: String,
    /** Fill of the tile's ring, or null for a metric that is not a share of a goal (no ring is drawn). */
    val progress: Float?,
)

@Composable
internal fun HomeMetric.title(): String = stringResource(
    when (this) {
        HomeMetric.Steps -> R.string.tile_steps
        HomeMetric.Distance -> R.string.metric_distance
        HomeMetric.Floors -> R.string.metric_floors
        HomeMetric.Calories -> R.string.metric_calories
        HomeMetric.RestingHeartRate -> R.string.tile_resting_hr
        HomeMetric.HeartRate -> R.string.tile_heart_rate
        HomeMetric.Stress -> R.string.metric_stress
        HomeMetric.BodyBattery -> R.string.tile_body_battery
        HomeMetric.FitnessAge -> R.string.tile_fitness_age
        HomeMetric.Respiration -> R.string.tile_respiration
        HomeMetric.PulseOx -> R.string.tile_pulse_ox
        HomeMetric.Weight -> R.string.tile_weight
        HomeMetric.Hydration -> R.string.tile_hydration
        HomeMetric.Vo2Max -> R.string.tile_vo2
        HomeMetric.IntensityMinutes -> R.string.tile_intensity
    },
)

@Composable
internal fun tileSpec(metric: HomeMetric, s: DailySummary): MetricTileSpec {
    val colors = MaterialTheme.metricColors
    val title = metric.title()
    return when (metric) {
        HomeMetric.Steps -> MetricTileSpec(
            title, Icons.AutoMirrored.Outlined.DirectionsWalk, colors.steps, formatNumber(s.steps),
            stringResource(R.string.tile_steps_goal, formatNumber(s.stepsGoal)),
            stringResource(R.string.tile_steps_left, formatNumber(s.stepsLeft)),
            s.steps / s.stepsGoal.toFloat(),
        )
        HomeMetric.Distance -> MetricTileSpec(
            title, Icons.Outlined.Straighten, colors.steps, formatDecimal(s.distanceKm),
            stringResource(R.string.tile_distance_goal, formatDecimal(s.distanceGoalKm, 0)),
            "", (s.distanceKm / s.distanceGoalKm).toFloat(),
        )
        HomeMetric.Floors -> MetricTileSpec(
            title, Icons.Outlined.Stairs, colors.sleep, s.floors.toString(),
            stringResource(R.string.tile_floors_goal, s.floorsGoal),
            stringResource(R.string.tile_floors_left, s.floorsLeft),
            s.floors / s.floorsGoal.toFloat(),
        )
        HomeMetric.Calories -> MetricTileSpec(
            title, Icons.Outlined.LocalFireDepartment, colors.battery, formatNumber(s.calories),
            stringResource(R.string.tile_calories_unit), stringResource(R.string.tile_calories_sub),
            s.calories / CALORIE_GOAL,
        )
        HomeMetric.RestingHeartRate -> MetricTileSpec(
            title, Icons.Outlined.Favorite, colors.heartRate, s.restingHeartRate.toString(),
            stringResource(DesignR.string.unit_bpm),
            stringResource(R.string.tile_resting_hr_sub, s.restingHeartRateAverage),
            s.restingHeartRate / 100f,
        )
        HomeMetric.Stress -> MetricTileSpec(
            title, Icons.Outlined.SelfImprovement, colors.sleep, s.stress.toString(),
            stringResource(R.string.tile_stress_unit),
            stringResource(
                // Garmin's bands: rest 0-25, low 26-50, medium 51-75, high 76-100.
                when (StressDay.band(s.stress)) {
                    StressBand.Rest -> R.string.tile_stress_calm
                    StressBand.Low -> R.string.tile_stress_low
                    StressBand.Medium -> R.string.tile_stress_moderate
                    StressBand.High -> R.string.tile_stress_high
                },
            ),
            s.stress / 100f,
        )
        HomeMetric.BodyBattery -> MetricTileSpec(
            title, Icons.Outlined.BatteryChargingFull, colors.battery, s.bodyBattery.toString(),
            stringResource(R.string.tile_now), stringResource(R.string.tile_body_battery_sub, s.bodyBatteryAtWake),
            s.bodyBattery / 100f,
        )
        HomeMetric.HeartRate -> MetricTileSpec(
            title, Icons.Outlined.Favorite, colors.heartRate, s.heartRate?.toString() ?: DASH,
            stringResource(R.string.tile_heart_rate_unit), stringResource(R.string.tile_heart_rate_live), (s.heartRate ?: 0) / HEART_RATE_SCALE,
        )
        HomeMetric.FitnessAge -> fitnessAgeSpec(title, s, colors.fitness)
        HomeMetric.Respiration -> MetricTileSpec(
            title, Icons.Outlined.Air, colors.steps, s.respiration?.toString() ?: DASH,
            stringResource(R.string.tile_respiration_unit), "", (s.respiration ?: 0) / RESPIRATION_SCALE,
        )
        HomeMetric.PulseOx -> MetricTileSpec(
            title, Icons.Outlined.Opacity, colors.heartRate, s.pulseOx?.let { "$it%" } ?: DASH,
            stringResource(R.string.tile_pulse_ox_unit), "", (s.pulseOx ?: 0) / PERCENT,
        )
        HomeMetric.Weight -> MetricTileSpec(
            title, Icons.Outlined.MonitorWeight, colors.fitness, s.weightKg?.let { formatDecimal(it, 1) } ?: DASH,
            stringResource(R.string.tile_weight_unit),
            s.weightChangeKg?.let { stringResource(R.string.tile_weight_change, signed(it)) } ?: stringResource(R.string.tile_weight_tap),
            0f,
        )
        HomeMetric.Hydration -> MetricTileSpec(
            title, Icons.Outlined.WaterDrop, colors.steps, formatNumber(s.hydrationMl),
            stringResource(R.string.tile_hydration_unit),
            stringResource(R.string.tile_hydration_goal, formatNumber(s.hydrationGoalMl)),
            s.hydrationMl / s.hydrationGoalMl.toFloat(),
        )
        HomeMetric.Vo2Max -> MetricTileSpec(
            title, Icons.Outlined.Speed, colors.fitness, s.vo2Max?.toString() ?: DASH,
            stringResource(R.string.tile_vo2_unit), "", (s.vo2Max ?: 0) / VO2_SCALE,
        )
        HomeMetric.IntensityMinutes -> MetricTileSpec(
            title, Icons.Outlined.Bolt, colors.battery, s.intensityMinutesWeek.toString(),
            stringResource(R.string.tile_intensity_unit),
            stringResource(R.string.tile_intensity_goal, s.intensityGoal),
            s.intensityMinutesWeek / s.intensityGoal.toFloat(),
        )
    }
}

private fun signed(value: Double): String = (if (value > 0) "+" else "") + formatDecimal(value, 1)

@Composable
private fun fitnessAgeSpec(title: String, s: DailySummary, color: Color): MetricTileSpec {
    val delta = s.actualAge - s.fitnessAge
    val subtitle = when {
        delta > 0 -> stringResource(R.string.tile_fitness_age_younger, delta)
        delta < 0 -> stringResource(R.string.tile_fitness_age_older, abs(delta))
        else -> stringResource(R.string.tile_fitness_age_equal)
    }
    return MetricTileSpec(
        title, Icons.Outlined.Insights, color, if (s.fitnessAge > 0) s.fitnessAge.toString() else "–",
        stringResource(R.string.tile_years), if (s.fitnessAge > 0 && s.actualAge > 0) subtitle else "",
        null,
    )
}

private const val DASH = "–"
private const val RESPIRATION_SCALE = 30f
private const val HEART_RATE_SCALE = 200f
private const val PERCENT = 100f
private const val VO2_SCALE = 60f
private const val CALORIE_GOAL = 2_500f
