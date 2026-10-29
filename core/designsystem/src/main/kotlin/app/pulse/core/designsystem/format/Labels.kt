package app.pulse.core.designsystem.format

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.DirectionsBike
import androidx.compose.material.icons.automirrored.outlined.DirectionsRun
import androidx.compose.material.icons.automirrored.outlined.DirectionsWalk
import androidx.compose.material.icons.outlined.Bolt
import androidx.compose.material.icons.outlined.FitnessCenter
import androidx.compose.material.icons.outlined.Hiking
import androidx.compose.material.icons.outlined.Loop
import androidx.compose.material.icons.outlined.MonitorHeart
import androidx.compose.material.icons.outlined.Pool
import androidx.compose.material.icons.outlined.Rowing
import androidx.compose.material.icons.outlined.SelfImprovement
import androidx.compose.material.icons.outlined.Timer
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import app.pulse.core.designsystem.R
import app.pulse.core.model.TrainingEffectLabel
import app.pulse.core.model.Workout
import app.pulse.core.model.WorkoutType

@Composable
fun TrainingEffectLabel.displayName(): String = stringResource(
    when (this) {
        TrainingEffectLabel.Recovery -> R.string.effect_recovery
        TrainingEffectLabel.Maintaining -> R.string.effect_maintaining
        TrainingEffectLabel.Improving -> R.string.effect_improving
        TrainingEffectLabel.HighlyImproving -> R.string.effect_highly_improving
    },
)

@Composable
fun WorkoutType.displayName(): String = stringResource(
    when (this) {
        WorkoutType.Run -> R.string.workout_run
        WorkoutType.Ride -> R.string.workout_ride
        WorkoutType.Strength -> R.string.workout_strength
        WorkoutType.Walk -> R.string.workout_walk
        WorkoutType.Cardio -> R.string.workout_cardio
        WorkoutType.Hike -> R.string.workout_hike
        WorkoutType.Swim -> R.string.workout_swim
        WorkoutType.Yoga -> R.string.workout_yoga
        WorkoutType.Hiit -> R.string.workout_hiit
        WorkoutType.Rowing -> R.string.workout_rowing
        WorkoutType.Elliptical -> R.string.workout_elliptical
        WorkoutType.Other -> R.string.workout_other
    },
)

val WorkoutType.icon: ImageVector
    get() = when (this) {
        WorkoutType.Run -> Icons.AutoMirrored.Outlined.DirectionsRun
        WorkoutType.Ride -> Icons.AutoMirrored.Outlined.DirectionsBike
        WorkoutType.Strength -> Icons.Outlined.FitnessCenter
        WorkoutType.Walk -> Icons.AutoMirrored.Outlined.DirectionsWalk
        WorkoutType.Cardio -> Icons.Outlined.MonitorHeart
        WorkoutType.Hike -> Icons.Outlined.Hiking
        WorkoutType.Swim -> Icons.Outlined.Pool
        WorkoutType.Yoga -> Icons.Outlined.SelfImprovement
        WorkoutType.Hiit -> Icons.Outlined.Bolt
        WorkoutType.Rowing -> Icons.Outlined.Rowing
        WorkoutType.Elliptical -> Icons.Outlined.Loop
        WorkoutType.Other -> Icons.Outlined.Timer
    }

@Composable
fun Workout.displayTitle(): String = title.ifBlank { type.displayName() }
