package app.pulse.feature.device

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.pulse.core.data.repository.WatchFilesRepository
import app.pulse.core.model.SuggestedWorkout
import app.pulse.core.model.WatchFile
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

internal data class WatchFilesUiState(
    val files: List<WatchFile> = emptyList(),
    val suggestions: List<SuggestedWorkout> = emptyList(),
    val importFailed: Boolean = false,
)

@HiltViewModel
internal class WatchFilesViewModel @Inject constructor(
    private val repository: WatchFilesRepository,
) : ViewModel() {

    private val importFailed = MutableStateFlow(false)

    val uiState: StateFlow<WatchFilesUiState> = combine(repository.observeFiles(), importFailed) { files, failed ->
        WatchFilesUiState(files, repository.suggestions, failed)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), WatchFilesUiState(suggestions = repository.suggestions))

    fun onFilePicked(uri: String) {
        viewModelScope.launch {
            importFailed.update { false }
            repository.importFile(uri).onFailure { importFailed.update { true } }
        }
    }

    fun onSendSuggestion(id: String) {
        viewModelScope.launch { repository.sendSuggestion(id) }
    }

    fun onRemove(id: String) {
        viewModelScope.launch { repository.remove(id) }
    }

    private companion object {
        const val STOP_TIMEOUT_MS = 5_000L
    }
}
