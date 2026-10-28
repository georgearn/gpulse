package app.pulse.core.designsystem.format

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.DirectionsBike
import androidx.compose.material.icons.automirrored.filled.DirectionsRun
import androidx.compose.material.icons.automirrored.filled.DirectionsWalk
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.FitnessCenter
import androidx.compose.material.icons.filled.Hiking
import androidx.compose.material.icons.filled.Loop
import androidx.compose.material.icons.filled.MonitorHeart
import androidx.compose.material.icons.filled.Pool
import androidx.compose.material.icons.filled.Rowing
import androidx.compose.material.icons.filled.SelfImprovement
import androidx.compose.material.icons.filled.Timer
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
        WorkoutType.Run -> Icons.AutoMirrored.Filled.DirectionsRun
        WorkoutType.Ride -> Icons.AutoMirrored.Filled.DirectionsBike
        WorkoutType.Strength -> Icons.Filled.FitnessCenter
        WorkoutType.Walk -> Icons.AutoMirrored.Filled.DirectionsWalk
        WorkoutType.Cardio -> Icons.Filled.MonitorHeart
        WorkoutType.Hike -> Icons.Filled.Hiking
        WorkoutType.Swim -> Icons.Filled.Pool
        WorkoutType.Yoga -> Icons.Filled.SelfImprovement
        WorkoutType.Hiit -> Icons.Filled.Bolt
        WorkoutType.Rowing -> Icons.Filled.Rowing
        WorkoutType.Elliptical -> Icons.Filled.Loop
        WorkoutType.Other -> Icons.Filled.Timer
    }

@Composable
fun Workout.displayTitle(): String = title.ifBlank { type.displayName() }
