package app.pulse

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.pulse.core.data.repository.GarminRepository
import app.pulse.core.data.repository.UserPreferencesRepository
import app.pulse.core.model.MeasurementSystem
import app.pulse.core.model.UnitSystem
import app.pulse.core.model.UserPreferences
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import javax.inject.Inject

@HiltViewModel
class MainViewModel @Inject constructor(
    preferences: UserPreferencesRepository,
    private val repository: GarminRepository,
) : ViewModel() {
    /** Null until the stored settings have been read, so the setup screen does not flash up for a returning user. */
    val preferences: StateFlow<UserPreferences?> = preferences.preferences
        .stateIn(viewModelScope, SharingStarted.Eagerly, null)

    /** The user's own choice, else the account's. */
    val units: StateFlow<UnitSystem> = combine(preferences.preferences, repository.profile) { prefs, profile ->
        prefs.unitSystem ?: if (profile?.measurementSystem == MeasurementSystem.Imperial) UnitSystem.Imperial else UnitSystem.Metric
    }.stateIn(viewModelScope, SharingStarted.Eagerly, UnitSystem.Metric)

    /** Refreshes when the app comes to the front and the last fetch is old; does nothing before setup is done. */
    suspend fun refreshIfStale() {
        if (preferences.value?.setupDone != true) return
        val last = repository.status.value.lastSuccessMillis
        if (last == null || System.currentTimeMillis() - last > STALE_MILLIS) repository.refresh()
    }

    private companion object {
        const val STALE_MILLIS = 10 * 60_000L
    }
}
