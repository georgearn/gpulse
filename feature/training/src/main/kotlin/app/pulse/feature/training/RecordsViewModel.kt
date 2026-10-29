package app.pulse.feature.training

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.pulse.core.data.repository.RecordsRepository
import app.pulse.core.data.repository.UserPreferencesRepository
import app.pulse.core.model.PersonalRecord
import app.pulse.core.model.RecordKind
import app.pulse.core.model.RecordSport
import app.pulse.core.model.UnitSystem
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import javax.inject.Inject

internal data class RecordsUiState(
    val sport: RecordSport = RecordSport.Running,
    val records: List<PersonalRecord> = emptyList(),
    val newest: PersonalRecord? = null,
    val isLoading: Boolean = true,
)

@HiltViewModel
internal class RecordsViewModel @Inject constructor(
    repository: RecordsRepository,
    preferences: UserPreferencesRepository,
) : ViewModel() {

    private val sport = MutableStateFlow(RecordSport.Running)

    val uiState: StateFlow<RecordsUiState> = combine(repository.observeRecords(), sport, preferences.preferences) { all, selected, prefs ->
        // The mile record only makes sense in imperial units and the 1 km record only in metric; empty ones are hidden.
        val unitless = if (prefs.unitSystem == UnitSystem.Metric) RecordKind.FastestMile else RecordKind.Fastest1K
        val visible = all.filter { it.kind != unitless && (it.seconds != null || it.meters != null || it.count != null) }
        RecordsUiState(
            sport = selected,
            records = visible.filter { it.sport == selected },
            newest = visible.filter { it.isNew }.maxByOrNull { it.date ?: java.time.LocalDate.MIN },
            isLoading = false,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), RecordsUiState())

    fun onSportSelected(selected: RecordSport) {
        sport.value = selected
    }

    private companion object {
        const val STOP_TIMEOUT_MS = 5_000L
    }
}
