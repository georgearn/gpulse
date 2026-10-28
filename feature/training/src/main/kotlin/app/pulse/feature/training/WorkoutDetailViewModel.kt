package app.pulse.feature.training

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.pulse.core.data.repository.WorkoutRepository
import app.pulse.core.model.WorkoutDetail
import app.pulse.core.model.WorkoutEdit
import kotlinx.coroutines.launch
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import javax.inject.Inject

internal sealed interface WorkoutDetailUiState {
    data object Loading : WorkoutDetailUiState

    data object NotFound : WorkoutDetailUiState

    data class Content(val detail: WorkoutDetail) : WorkoutDetailUiState
}

@HiltViewModel
internal class WorkoutDetailViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val workouts: WorkoutRepository,
) : ViewModel() {

    private val workoutId: String = checkNotNull(savedStateHandle[WORKOUT_ID_KEY])

    fun save(edit: WorkoutEdit) {
        viewModelScope.launch { workouts.editWorkout(workoutId, edit) }
    }

    fun reset() {
        viewModelScope.launch { workouts.resetWorkout(workoutId) }
    }

    fun delete(onDone: () -> Unit) {
        viewModelScope.launch {
            workouts.deleteWorkout(workoutId)
            onDone()
        }
    }

    /** The workout as a GPX file (suggested name and text), or null when it has no GPS track. */
    suspend fun gpx(): Pair<String, String>? = workouts.exportGpx(workoutId)

    val uiState: StateFlow<WorkoutDetailUiState> = workouts.observeWorkoutDetail(workoutId)
        .map { detail ->
            if (detail == null) WorkoutDetailUiState.NotFound else WorkoutDetailUiState.Content(detail)
        }
        .catch { emit(WorkoutDetailUiState.NotFound) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), WorkoutDetailUiState.Loading)

    private companion object {
        const val WORKOUT_ID_KEY = "workoutId"
        const val STOP_TIMEOUT_MS = 5_000L
    }
}
