package app.pulse.feature.home

import app.pulse.core.model.DailySummary
import app.pulse.core.model.HeroMode
import app.pulse.core.model.HomeMetric
import app.pulse.core.model.WatchStatus
import app.pulse.core.model.WeekSummary
import app.pulse.core.model.Workout

internal sealed interface HomeUiState {
    data object Loading : HomeUiState

    data object Error : HomeUiState

    data class Content(
        val summary: DailySummary,
        val heroMode: HeroMode,
        val metrics: List<HomeMetric>,
        val watch: WatchStatus?,
        val week: WeekSummary,
        val lastWorkout: Workout?,
    ) : HomeUiState
}
