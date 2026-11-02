package app.pulse.core.designsystem.format

import androidx.annotation.StringRes
import androidx.compose.material.icons.Icons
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
import androidx.compose.material.icons.outlined.HeartBroken
import androidx.compose.ui.graphics.vector.ImageVector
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
        HealthFeature.FitnessAge -> Icons.Outlined.HeartBroken
    }
