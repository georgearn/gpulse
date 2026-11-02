package app.pulse.feature.calendar

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.pulse.core.data.repository.GarminRepository
import app.pulse.core.data.repository.UserPreferencesRepository
import app.pulse.core.model.Activity
import app.pulse.core.model.DaySummary
import app.pulse.core.model.HealthFeature
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import java.time.LocalDate
import java.time.YearMonth
import javax.inject.Inject

internal enum class CalendarMode { Steps, Workouts, Stress }

internal data class CalendarUiState(
    val month: YearMonth = YearMonth.now(),
    val mode: CalendarMode = CalendarMode.Steps,
    val modes: List<CalendarMode> = listOf(CalendarMode.Steps, CalendarMode.Workouts),
    val days: Map<LocalDate, DaySummary> = emptyMap(),
    val workouts: Map<LocalDate, List<Activity>> = emptyMap(),
    val selected: LocalDate = LocalDate.now(),
    val canGoNext: Boolean = false,
)

private data class Choice(val month: YearMonth, val mode: CalendarMode, val selected: LocalDate)

@HiltViewModel
internal class CalendarViewModel @Inject constructor(
    repository: GarminRepository,
    preferences: UserPreferencesRepository,
) : ViewModel() {
    private val choice = MutableStateFlow(Choice(YearMonth.now(), CalendarMode.Steps, LocalDate.now()))

    val state: StateFlow<CalendarUiState> = combine(choice, repository.days, repository.activities, preferences.preferences) { choice, days, activities, prefs ->
        val modes = buildList {
            add(CalendarMode.Steps)
            add(CalendarMode.Workouts)
            if (HealthFeature.Stress in prefs.healthFeatures) add(CalendarMode.Stress)
        }
        CalendarUiState(
            month = choice.month,
            mode = choice.mode.takeIf { it in modes } ?: CalendarMode.Steps,
            modes = modes,
            days = days.associateBy { it.date },
            workouts = activities.filter { it.sport in prefs.sportGroups }.groupBy { it.startedAt.toLocalDate() },
            selected = choice.selected,
            canGoNext = choice.month.isBefore(YearMonth.now()),
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), CalendarUiState())

    fun onMonth(delta: Long) = choice.update { it.copy(month = it.month.plusMonths(delta).coerceAtMost(YearMonth.now())) }

    fun onMode(mode: CalendarMode) = choice.update { it.copy(mode = mode) }

    fun onSelect(date: LocalDate) = choice.update { it.copy(selected = date) }

    private fun YearMonth.coerceAtMost(limit: YearMonth) = if (isAfter(limit)) limit else this

    private companion object {
        const val STOP_TIMEOUT_MS = 5_000L
    }
}
