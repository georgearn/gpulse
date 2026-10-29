package app.pulse

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.pulse.core.data.repository.UserPreferencesRepository
import app.pulse.core.data.repository.WatchRepository
import app.pulse.core.model.UserPreferences
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import javax.inject.Inject

@HiltViewModel
class MainViewModel @Inject constructor(
    preferences: UserPreferencesRepository,
    private val watch: WatchRepository,
) : ViewModel() {
    val preferences: StateFlow<UserPreferences> = preferences.preferences
        .stateIn(viewModelScope, SharingStarted.Eagerly, UserPreferences())

    /** Called every few minutes while the app is on screen; does nothing when auto sync is off. */
    suspend fun syncIfEnabled() {
        if (preferences.value.autoSync) watch.sync()
    }
}
