package app.pulse.feature.training

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.pulse.core.data.repository.PerformanceRepository
import app.pulse.core.model.PerformanceSnapshot
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import javax.inject.Inject

internal sealed interface PerformanceUiState {
    data object Loading : PerformanceUiState

    data object Error : PerformanceUiState

    data object Unavailable : PerformanceUiState

    data class Content(val snapshot: PerformanceSnapshot) : PerformanceUiState
}

@HiltViewModel
internal class PerformanceViewModel @Inject constructor(
    repository: PerformanceRepository,
) : ViewModel() {
    val uiState: StateFlow<PerformanceUiState> = repository.observeSnapshot()
        .map { snapshot -> if (snapshot == null) PerformanceUiState.Unavailable else PerformanceUiState.Content(snapshot) }
        .catch { emit(PerformanceUiState.Error) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), PerformanceUiState.Loading)

    private companion object {
        const val STOP_TIMEOUT_MS = 5_000L
    }
}
