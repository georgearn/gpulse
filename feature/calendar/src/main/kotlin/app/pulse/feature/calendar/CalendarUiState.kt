package app.pulse.feature.calendar

import androidx.compose.runtime.Stable
import app.pulse.core.model.DayRecord
import app.pulse.core.model.Workout
import java.time.LocalDate
import java.time.YearMonth

internal enum class CalendarMode { Steps, Stress, Floors }

internal data class CalendarUiState(
    val month: YearMonth = YearMonth.now(),
    val mode: CalendarMode = CalendarMode.Steps,
    val selectedDate: LocalDate = LocalDate.now(),
    val days: Map<LocalDate, DayRecord> = emptyMap(),
    val selectedWorkouts: List<Workout> = emptyList(),
) {
    val canGoNext: Boolean get() = month < YearMonth.now()
}

@Stable
internal interface CalendarActions {
    fun onModeSelected(mode: CalendarMode)
    fun onDaySelected(date: LocalDate)
    fun onPreviousMonth()
    fun onNextMonth()
}

internal fun DayRecord.progress(mode: CalendarMode): Float = when (mode) {
    CalendarMode.Steps -> steps / stepsGoal.coerceAtLeast(1).toFloat()
    CalendarMode.Floors -> floors / floorsGoal.coerceAtLeast(1).toFloat()
    CalendarMode.Stress -> (STRESS_CEILING - stress) / STRESS_RANGE
}

private const val STRESS_CEILING = 60f
private const val STRESS_RANGE = 30f
