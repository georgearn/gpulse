package app.pulse.feature.training

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.pulse.core.data.repository.GarminRepository
import app.pulse.core.model.Activity
import app.pulse.core.model.ActivityDetail
import app.pulse.core.model.HeartRateZones
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import javax.inject.Inject

internal sealed interface DetailState {
    data object Loading : DetailState
    data object Missing : DetailState
    data class Ready(val detail: ActivityDetail, val zones: HeartRateZones?, val recent: List<Activity>) : DetailState
}

@HiltViewModel
internal class WorkoutDetailViewModel @Inject constructor(
    savedState: SavedStateHandle,
    private val repository: GarminRepository,
) : ViewModel() {
    private val mutable = MutableStateFlow<DetailState>(DetailState.Loading)
    val state: StateFlow<DetailState> = mutable.asStateFlow()

    init {
        val id = savedState.get<Long>("workoutId")
        viewModelScope.launch {
            // The list is read from disk shortly after launch; wait for it before deciding a workout is missing.
            repository.status.first { it.loaded }
            val detail = id?.let { repository.activityDetail(it) }
            mutable.value = if (detail == null) {
                DetailState.Missing
            } else {
                // The workouts of the same sport before this one, newest first, for the comparisons in the analysis.
                val recent = repository.activities.value
                    .filter { it.sport == detail.activity.sport && it.startedAt.isBefore(detail.activity.startedAt) }
                    .take(RECENT_COUNT)
                DetailState.Ready(detail, repository.zones.value, recent)
            }
        }
    }

    private companion object {
        const val RECENT_COUNT = 10
    }
}
