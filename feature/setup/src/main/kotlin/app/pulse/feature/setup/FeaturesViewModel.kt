package app.pulse.feature.setup

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.pulse.core.data.repository.GarminRepository
import app.pulse.core.data.repository.UserPreferencesRepository
import app.pulse.core.model.HealthFeature
import app.pulse.core.model.SportGroup
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

internal data class FeaturesUiState(
    val health: Set<HealthFeature> = emptySet(),
    val sports: Set<SportGroup> = emptySet(),
    val dataFound: Set<HealthFeature> = emptySet(),
    val workoutCounts: Map<SportGroup, Int> = emptyMap(),
)

@HiltViewModel
internal class FeaturesViewModel @Inject constructor(
    private val preferences: UserPreferencesRepository,
    private val repository: GarminRepository,
) : ViewModel() {
    val state: StateFlow<FeaturesUiState> = combine(
        preferences.preferences, repository.days, repository.activities, repository.sleep,
    ) { prefs, _, _, _ ->
        val found = repository.availability()
        FeaturesUiState(prefs.healthFeatures, prefs.sportGroups, found.healthWithData, found.workoutCounts)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), FeaturesUiState())

    fun onHealth(feature: HealthFeature, on: Boolean) {
        viewModelScope.launch {
            val current = state.value.health
            preferences.setHealthFeatures(if (on) current + feature else current - feature)
            // A feature switched on after setup has nothing stored yet; fetch it now.
            if (on) repository.refresh()
        }
    }

    fun onSport(sport: SportGroup, on: Boolean) {
        viewModelScope.launch {
            val current = state.value.sports
            preferences.setSportGroups(if (on) current + sport else current - sport)
        }
    }

    private companion object {
        const val STOP_TIMEOUT_MS = 5_000L
    }
}
