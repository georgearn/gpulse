package app.pulse.feature.metrics

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.pulse.core.data.repository.TrendsRepository
import app.pulse.core.model.MetricTrend
import app.pulse.core.model.BodyBatteryDay
import app.pulse.core.model.StressDay
import app.pulse.core.model.TodayDetail
import app.pulse.core.model.TrendMetric
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import javax.inject.Inject

internal data class MetricsUiState(
    val selected: TrendMetric = TrendMetric.Steps,
    val trend: MetricTrend? = null,
    /** Today's stress through the day, shown with the stress trend. */
    val stressDay: StressDay? = null,
    /** Today's body battery through the day, shown with the body battery trend. */
    val batteryDay: BodyBatteryDay? = null,
    /** Today's curves and totals for the other metrics' detail cards. */
    val today: TodayDetail? = null,
)

@HiltViewModel
@OptIn(ExperimentalCoroutinesApi::class)
internal class MetricsViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val trends: TrendsRepository,
) : ViewModel() {

    private val selected = MutableStateFlow(
        savedStateHandle.get<String>(METRIC_KEY)?.let { name -> TrendMetric.entries.firstOrNull { it.name == name } }
            ?: TrendMetric.Steps,
    )

    val uiState: StateFlow<MetricsUiState> = selected
        .flatMapLatest { metric ->
            combine(
                trends.observeTrend(metric),
                trends.observeStressToday(),
                trends.observeBodyBatteryToday(),
                trends.observeToday(),
            ) { trend, stress, battery, today -> MetricsUiState(metric, trend, stress, battery, today) }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), MetricsUiState(selected.value))

    fun onMetricSelected(metric: TrendMetric) {
        selected.value = metric
    }

    private companion object {
        const val METRIC_KEY = "metric"
        const val STOP_TIMEOUT_MS = 5_000L
    }
}
