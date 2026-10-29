package app.pulse.feature.home

import androidx.compose.runtime.Stable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.pulse.core.data.repository.UserPreferencesRepository
import app.pulse.core.model.HeroMode
import app.pulse.core.model.HomeMetric
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

internal data class HomeEditUiState(
    val heroMode: HeroMode = HeroMode.Movement,
    val visible: List<HomeMetric> = HomeMetric.defaults,
) {
    val available: List<HomeMetric> get() = HomeMetric.entries.filterNot { it in visible }
}

@Stable
internal interface HomeEditActions {
    fun onHeroSelected(mode: HeroMode)
    fun onMetricAdded(metric: HomeMetric)
    fun onMetricRemoved(metric: HomeMetric)
    fun onMetricMoved(metric: HomeMetric, offset: Int)
}

@HiltViewModel
internal class HomeEditViewModel @Inject constructor(
    private val preferences: UserPreferencesRepository,
) : ViewModel(), HomeEditActions {

    val uiState: StateFlow<HomeEditUiState> = preferences.preferences
        .map { HomeEditUiState(it.heroMode, it.homeMetrics) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), HomeEditUiState())

    override fun onHeroSelected(mode: HeroMode) {
        viewModelScope.launch { preferences.setHeroMode(mode) }
    }

    override fun onMetricAdded(metric: HomeMetric) = updateMetrics { it + metric }

    override fun onMetricRemoved(metric: HomeMetric) = updateMetrics { it - metric }

    override fun onMetricMoved(metric: HomeMetric, offset: Int) = updateMetrics { list ->
        val from = list.indexOf(metric)
        val to = (from + offset).coerceIn(0, list.lastIndex)
        if (from < 0 || from == to) list else list.toMutableList().apply { add(to, removeAt(from)) }
    }

    private fun updateMetrics(transform: (List<HomeMetric>) -> List<HomeMetric>) {
        val next = transform(uiState.value.visible)
        viewModelScope.launch { preferences.setHomeMetrics(next) }
    }

    private companion object {
        const val STOP_TIMEOUT_MS = 5_000L
    }
}
