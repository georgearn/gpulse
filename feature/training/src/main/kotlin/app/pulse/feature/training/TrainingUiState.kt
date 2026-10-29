package app.pulse.feature.training

import app.pulse.core.model.WeekSummary
import app.pulse.core.model.Workout
import app.pulse.core.model.WorkoutType

internal enum class WorkoutFilter(val types: Set<WorkoutType>?) {
    All(null),
    Running(setOf(WorkoutType.Run)),
    Strength(setOf(WorkoutType.Strength)),
    Cycling(setOf(WorkoutType.Ride)),
}

internal sealed interface TrainingUiState {
    data object Loading : TrainingUiState

    data object Error : TrainingUiState

    data class Content(
        val week: WeekSummary,
        val workouts: List<Workout>,
        val filter: WorkoutFilter,
    ) : TrainingUiState
}
