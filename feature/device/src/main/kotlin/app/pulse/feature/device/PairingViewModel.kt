package app.pulse.feature.device

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.pulse.core.data.repository.PairingRepository
import app.pulse.core.model.NearbyWatch
import app.pulse.core.model.PairingState
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
internal class PairingViewModel @Inject constructor(
    private val repository: PairingRepository,
) : ViewModel() {

    private var scanJob: Job? = null

    val uiState: StateFlow<PairingState> = repository.observeState()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), PairingState())

    fun startScan() {
        scanJob?.cancel()
        scanJob = viewModelScope.launch { repository.startScan() }
    }

    fun onWatchSelected(watch: NearbyWatch) {
        scanJob?.cancel()
        viewModelScope.launch { repository.select(watch) }
    }

    fun reset() {
        scanJob?.cancel()
        repository.reset()
    }

    private companion object {
        const val STOP_TIMEOUT_MS = 5_000L
    }
}
