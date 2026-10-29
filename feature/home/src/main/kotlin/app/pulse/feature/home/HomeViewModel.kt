package app.pulse.feature.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.pulse.core.data.repository.BodyLogRepository
import app.pulse.core.data.repository.DailyMetricsRepository
import app.pulse.core.data.repository.UserPreferencesRepository
import app.pulse.core.data.repository.WatchRepository
import app.pulse.core.data.repository.WorkoutRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
internal class HomeViewModel @Inject constructor(
    dailyMetrics: DailyMetricsRepository,
    workouts: WorkoutRepository,
    watch: WatchRepository,
    preferences: UserPreferencesRepository,
    private val bodyLog: BodyLogRepository,
) : ViewModel() {

    fun onLogWeight(kg: Double) {
        viewModelScope.launch { bodyLog.logWeight(kg) }
    }

    fun onAddWater(ml: Int) {
        viewModelScope.launch { bodyLog.addWater(ml) }
    }

    val uiState: StateFlow<HomeUiState> = combine(
        dailyMetrics.observeToday(),
        preferences.preferences,
        watch.observeStatus(),
        workouts.observeWeekSummary(),
        workouts.observeWorkouts(),
    ) { summary, prefs, watchStatus, week, workoutList ->
        HomeUiState.Content(
            summary = summary,
            heroMode = prefs.heroMode,
            metrics = prefs.homeMetrics,
            watch = watchStatus,
            week = week,
            lastWorkout = workoutList.maxByOrNull { it.startedAt },
        ) as HomeUiState
    }
        .catch { emit(HomeUiState.Error) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), HomeUiState.Loading)

    private companion object {
        const val STOP_TIMEOUT_MS = 5_000L
    }
}
