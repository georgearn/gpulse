package app.pulse.core.designsystem.format

import androidx.annotation.StringRes
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.BatteryChargingFull
import androidx.compose.material.icons.outlined.Bedtime
import androidx.compose.material.icons.outlined.DirectionsBike
import androidx.compose.material.icons.outlined.DirectionsRun
import androidx.compose.material.icons.outlined.DirectionsWalk
import androidx.compose.material.icons.outlined.Favorite
import androidx.compose.material.icons.outlined.FitnessCenter
import androidx.compose.material.icons.outlined.Air
import androidx.compose.material.icons.outlined.Pool
import androidx.compose.material.icons.outlined.Restaurant
import androidx.compose.material.icons.outlined.SelfImprovement
import androidx.compose.material.icons.outlined.Sports
import androidx.compose.material.icons.outlined.MonitorWeight
import androidx.compose.material.icons.outlined.WaterDrop
import androidx.compose.material.icons.outlined.Timeline
import androidx.compose.material.icons.outlined.Speed
import androidx.compose.material.icons.outlined.Cake
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.pulse.core.designsystem.theme.metricColors
import app.pulse.core.designsystem.R
import app.pulse.core.model.HealthFeature
import app.pulse.core.model.SportGroup

@get:StringRes
val SportGroup.labelRes: Int
    get() = when (this) {
        SportGroup.Running -> R.string.sport_running
        SportGroup.Cycling -> R.string.sport_cycling
        SportGroup.Walking -> R.string.sport_walking
        SportGroup.Swimming -> R.string.sport_swimming
        SportGroup.Strength -> R.string.sport_strength
        SportGroup.Cardio -> R.string.sport_cardio
        SportGroup.Other -> R.string.sport_other
    }

val SportGroup.icon: ImageVector
    get() = when (this) {
        SportGroup.Running -> Icons.Outlined.DirectionsRun
        SportGroup.Cycling -> Icons.Outlined.DirectionsBike
        SportGroup.Walking -> Icons.Outlined.DirectionsWalk
        SportGroup.Swimming -> Icons.Outlined.Pool
        SportGroup.Strength -> Icons.Outlined.FitnessCenter
        SportGroup.Cardio -> Icons.Outlined.Speed
        SportGroup.Other -> Icons.Outlined.Sports
    }

@get:StringRes
val HealthFeature.labelRes: Int
    get() = when (this) {
        HealthFeature.Sleep -> R.string.feature_sleep
        HealthFeature.Heart -> R.string.feature_heart
        HealthFeature.Stress -> R.string.feature_stress
        HealthFeature.Breathing -> R.string.feature_breathing
        HealthFeature.Hrv -> R.string.feature_hrv
        HealthFeature.Weight -> R.string.feature_weight
        HealthFeature.Hydration -> R.string.feature_hydration
        HealthFeature.Nutrition -> R.string.feature_nutrition
        HealthFeature.FitnessAge -> R.string.feature_fitness_age
        HealthFeature.BodyBattery -> R.string.feature_body_battery
    }

val HealthFeature.icon: ImageVector
    get() = when (this) {
        HealthFeature.Sleep -> Icons.Outlined.Bedtime
        HealthFeature.Heart -> Icons.Outlined.Favorite
        HealthFeature.Stress -> Icons.Outlined.SelfImprovement
        HealthFeature.Breathing -> Icons.Outlined.Air
        HealthFeature.Hrv -> Icons.Outlined.Timeline
        HealthFeature.Weight -> Icons.Outlined.MonitorWeight
        HealthFeature.Hydration -> Icons.Outlined.WaterDrop
        HealthFeature.Nutrition -> Icons.Outlined.Restaurant
        HealthFeature.FitnessAge -> Icons.Outlined.Cake
        HealthFeature.BodyBattery -> Icons.Outlined.BatteryChargingFull
    }

/** The colour a health feature wears on tiles and rows, from the active palette's data colours. */
val HealthFeature.tint: Color
    @Composable
    @ReadOnlyComposable
    get() = with(MaterialTheme.metricColors) {
        when (this@tint) {
            HealthFeature.Sleep -> sleep
            HealthFeature.Heart -> heartRate
            HealthFeature.Stress -> stress
            HealthFeature.Breathing -> breathing
            HealthFeature.Hrv -> hrv
            HealthFeature.Weight -> weight
            HealthFeature.Hydration -> hydration
            HealthFeature.Nutrition -> nutrition
            HealthFeature.FitnessAge -> fitnessAge
            HealthFeature.BodyBattery -> battery
        }
    }

/** The colour of a workout type, so the sports can be told apart at a glance. */
val SportGroup.tint: Color
    @Composable
    @ReadOnlyComposable
    get() = with(MaterialTheme.metricColors) {
        when (this@tint) {
            SportGroup.Running -> heartRate
            SportGroup.Cycling -> success
            SportGroup.Walking -> steps
            SportGroup.Swimming -> breathing
            SportGroup.Strength -> hrv
            SportGroup.Cardio -> stress
            SportGroup.Other -> MaterialTheme.colorScheme.onSurfaceVariant
        }
    }

/** An icon on a square of its own colour at low strength, used for health features and sports. */
@Composable
fun TintedIcon(icon: ImageVector, tint: Color, modifier: Modifier = Modifier, size: Dp = 32.dp) {
    Box(
        modifier = modifier.size(size).background(tint.copy(alpha = TINT_BACKGROUND_ALPHA), MaterialTheme.shapes.small),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(size * ICON_SHARE))
    }
}

private const val TINT_BACKGROUND_ALPHA = 0.16f
private const val ICON_SHARE = 0.62f
