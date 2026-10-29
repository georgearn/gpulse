package app.pulse.feature.training

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.pulse.core.data.repository.WorkoutRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import javax.inject.Inject

@HiltViewModel
internal class TrainingViewModel @Inject constructor(
    workouts: WorkoutRepository,
) : ViewModel() {

    private val filter = MutableStateFlow(WorkoutFilter.All)

    val uiState: StateFlow<TrainingUiState> = combine(
        workouts.observeWeekSummary(),
        workouts.observeWorkouts(),
        filter,
    ) { week, list, selected ->
        val visible = selected.types?.let { types -> list.filter { it.type in types } } ?: list
        TrainingUiState.Content(week, visible.sortedByDescending { it.startedAt }, selected) as TrainingUiState
    }
        .catch { emit(TrainingUiState.Error) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), TrainingUiState.Loading)

    fun onFilterSelected(selected: WorkoutFilter) {
        filter.value = selected
    }

    private companion object {
        const val STOP_TIMEOUT_MS = 5_000L
    }
}
