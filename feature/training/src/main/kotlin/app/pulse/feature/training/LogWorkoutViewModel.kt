package app.pulse.feature.training

import androidx.compose.runtime.Stable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.pulse.core.data.repository.ManualWorkoutRepository
import app.pulse.core.model.ManualWorkoutInput
import app.pulse.core.model.WorkoutType
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import javax.inject.Inject

internal data class LogWorkoutUiState(
    val type: WorkoutType = WorkoutType.Run,
    val date: LocalDate = LocalDate.now(),
    val time: LocalTime = LocalTime.of(DEFAULT_HOUR, DEFAULT_MINUTE),
    val durationMinutes: String = DEFAULT_DURATION,
    val distanceKm: String = "",
    val heartRate: String = "",
    val effort: Int = DEFAULT_EFFORT,
    val notes: String = "",
    val isSaving: Boolean = false,
) {
    private val minutes: Int? get() = durationMinutes.toIntOrNull()?.takeIf { it > 0 }
    private val distanceMeters: Int? get() = distanceKm.replace(',', '.').toDoubleOrNull()?.let { (it * METERS_PER_KM).toInt() }
    val canSave: Boolean get() = minutes != null && !isSaving

    fun toInput(): ManualWorkoutInput? = minutes?.let { duration ->
        ManualWorkoutInput(
            type = type,
            startedAt = LocalDateTime.of(date, time),
            durationSeconds = duration * SECONDS_PER_MINUTE,
            distanceMeters = distanceMeters,
            averageHeartRate = heartRate.toIntOrNull(),
            effort = effort,
            notes = notes.trim(),
        )
    }

    private companion object {
        const val DEFAULT_HOUR = 18
        const val DEFAULT_MINUTE = 30
        const val DEFAULT_DURATION = "45"
        const val DEFAULT_EFFORT = 6
        const val METERS_PER_KM = 1_000
        const val SECONDS_PER_MINUTE = 60
    }
}

internal sealed interface LogWorkoutEffect {
    data object Saved : LogWorkoutEffect
}

@Stable
internal interface LogWorkoutActions {
    fun onTypeSelected(type: WorkoutType)
    fun onDateSelected(date: LocalDate)
    fun onTimeSelected(time: LocalTime)
    fun onDurationChanged(value: String)
    fun onDistanceChanged(value: String)
    fun onHeartRateChanged(value: String)
    fun onEffortChanged(value: Int)
    fun onNotesChanged(value: String)
    fun onSave()
}

@HiltViewModel
internal class LogWorkoutViewModel @Inject constructor(
    private val repository: ManualWorkoutRepository,
) : ViewModel(), LogWorkoutActions {

    private val state = MutableStateFlow(LogWorkoutUiState())
    val uiState: StateFlow<LogWorkoutUiState> = state.asStateFlow()

    private val effectChannel = Channel<LogWorkoutEffect>(Channel.BUFFERED)
    val effects = effectChannel.receiveAsFlow()

    override fun onTypeSelected(type: WorkoutType) = state.update { it.copy(type = type) }

    override fun onDateSelected(date: LocalDate) = state.update { it.copy(date = date) }

    override fun onTimeSelected(time: LocalTime) = state.update { it.copy(time = time) }

    override fun onDurationChanged(value: String) = state.update { it.copy(durationMinutes = value.filter(Char::isDigit).take(MAX_DIGITS)) }

    override fun onDistanceChanged(value: String) = state.update { it.copy(distanceKm = value.filter { c -> c.isDigit() || c == '.' || c == ',' }.take(MAX_DIGITS)) }

    override fun onHeartRateChanged(value: String) = state.update { it.copy(heartRate = value.filter(Char::isDigit).take(MAX_HEART_RATE_DIGITS)) }

    override fun onEffortChanged(value: Int) = state.update { it.copy(effort = value.coerceIn(1, MAX_EFFORT)) }

    override fun onNotesChanged(value: String) = state.update { it.copy(notes = value.take(MAX_NOTES)) }

    override fun onSave() {
        val input = state.value.toInput() ?: return
        state.update { it.copy(isSaving = true) }
        viewModelScope.launch {
            repository.log(input)
            effectChannel.send(LogWorkoutEffect.Saved)
        }
    }

    private companion object {
        const val MAX_DIGITS = 6
        const val MAX_HEART_RATE_DIGITS = 3
        const val MAX_EFFORT = 10
        const val MAX_NOTES = 500
    }
}
