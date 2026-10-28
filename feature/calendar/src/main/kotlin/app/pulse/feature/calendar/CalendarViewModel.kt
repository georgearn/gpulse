package app.pulse.feature.calendar

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.pulse.core.data.repository.DayHistoryRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import java.time.LocalDate
import java.time.YearMonth
import javax.inject.Inject

@HiltViewModel
@OptIn(ExperimentalCoroutinesApi::class)
internal class CalendarViewModel @Inject constructor(
    private val history: DayHistoryRepository,
) : ViewModel(), CalendarActions {

    private val month = MutableStateFlow(YearMonth.now())
    private val mode = MutableStateFlow(CalendarMode.Steps)
    private val selected = MutableStateFlow(LocalDate.now())

    private val days = month.flatMapLatest { history.observeMonth(it) }

    private val selectedWorkouts = combine(days, selected) { records, date ->
        records.firstOrNull { it.date == date }?.workoutIds.orEmpty()
    }.flatMapLatest { ids -> history.observeWorkouts(ids) }

    val uiState: StateFlow<CalendarUiState> = combine(month, mode, selected, days, selectedWorkouts) { m, md, sel, records, workouts ->
        CalendarUiState(m, md, sel, records.associateBy { it.date }, workouts)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), CalendarUiState())

    override fun onModeSelected(mode: CalendarMode) {
        this.mode.value = mode
    }

    override fun onDaySelected(date: LocalDate) {
        selected.value = date
    }

    override fun onPreviousMonth() = shiftMonth(-1)

    override fun onNextMonth() = shiftMonth(1)

    private fun shiftMonth(delta: Long) {
        val target = month.value.plusMonths(delta)
        if (target > YearMonth.now()) return
        month.value = target
        selected.value = if (target == YearMonth.now()) LocalDate.now() else target.atDay(1)
    }

    private companion object {
        const val STOP_TIMEOUT_MS = 5_000L
    }
}
