package app.pulse.feature.setup

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.pulse.core.data.repository.ConnectResult
import app.pulse.core.data.repository.GarminAccess
import app.pulse.core.data.repository.GarminRepository
import app.pulse.core.data.repository.UserPreferencesRepository
import app.pulse.core.model.HealthFeature
import app.pulse.core.model.SportGroup
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.LocalDate
import javax.inject.Inject

internal enum class SetupStep { Welcome, Key, Connecting, Features }

internal data class SetupUiState(
    val step: SetupStep = SetupStep.Welcome,
    val key: String = "",
    val expiryDays: Int = DEFAULT_EXPIRY_DAYS,
    val problem: KeyProblem? = null,
    val dataFound: Set<HealthFeature> = emptySet(),
    val workoutCounts: Map<SportGroup, Int> = emptyMap(),
    val health: Set<HealthFeature> = emptySet(),
    val sports: Set<SportGroup> = emptySet(),
)

internal const val DEFAULT_EXPIRY_DAYS = 365

@HiltViewModel
internal class SetupViewModel @Inject constructor(
    private val access: GarminAccess,
    private val repository: GarminRepository,
    private val preferences: UserPreferencesRepository,
) : ViewModel() {
    private val mutableState = MutableStateFlow(SetupUiState())
    val state: StateFlow<SetupUiState> = mutableState.asStateFlow()

    fun onContinue() = mutableState.update { it.copy(step = SetupStep.Key) }

    fun onBack() = mutableState.update { it.copy(step = SetupStep.Welcome, problem = null) }

    fun onKeyChange(key: String) = mutableState.update { it.copy(key = key.trim(), problem = null) }

    fun onExpiryChange(days: Int) = mutableState.update { it.copy(expiryDays = days) }

    fun onConnect() {
        val current = mutableState.value
        if (current.key.isBlank()) return
        mutableState.update { it.copy(step = SetupStep.Connecting, problem = null) }
        viewModelScope.launch {
            val result = access.connect(current.key, LocalDate.now().plusDays(current.expiryDays.toLong()))
            if (result != ConnectResult.Connected) {
                mutableState.update {
                    it.copy(
                        step = SetupStep.Key,
                        problem = when (result) {
                            ConnectResult.KeyRejected -> KeyProblem.Rejected
                            ConnectResult.Offline -> KeyProblem.Offline
                            else -> KeyProblem.Failed
                        },
                    )
                }
                return@launch
            }
            // Fetch everything once so each feature can say whether the account has data for it.
            repository.refresh(HealthFeature.entries.toSet())
            val found = repository.availability()
            mutableState.update {
                it.copy(
                    step = SetupStep.Features,
                    key = "",
                    dataFound = found.healthWithData,
                    workoutCounts = found.workoutCounts,
                    health = found.healthWithData,
                    sports = found.workoutCounts.filterValues { count -> count > 0 }.keys,
                )
            }
        }
    }

    fun onHealth(feature: HealthFeature, on: Boolean) =
        mutableState.update { it.copy(health = if (on) it.health + feature else it.health - feature) }

    fun onSport(sport: SportGroup, on: Boolean) =
        mutableState.update { it.copy(sports = if (on) it.sports + sport else it.sports - sport) }

    fun onFinish(done: () -> Unit) {
        val current = mutableState.value
        viewModelScope.launch {
            preferences.setHealthFeatures(current.health)
            preferences.setSportGroups(current.sports)
            preferences.setSetupDone(true)
            done()
        }
    }
}
