package app.pulse.feature.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.pulse.core.data.repository.UserPreferencesRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

internal data class EditUiState(val blocks: List<String> = emptyList(), val hidden: Set<String> = emptySet())

@HiltViewModel
internal class HomeEditViewModel @Inject constructor(private val preferences: UserPreferencesRepository) : ViewModel() {
    val state: StateFlow<EditUiState> = preferences.preferences
        .map { EditUiState(orderedBlocks(it.healthFeatures, it.homeOrder), it.homeHidden) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), EditUiState())

    fun onMove(key: String, delta: Int) {
        val current = state.value
        val from = current.blocks.indexOf(key)
        val to = from + delta
        if (from < 0 || to !in current.blocks.indices) return
        val moved = current.blocks.toMutableList().apply { add(to, removeAt(from)) }
        viewModelScope.launch { preferences.setHomeLayout(moved, current.hidden) }
    }

    fun onVisible(key: String, visible: Boolean) {
        val current = state.value
        viewModelScope.launch { preferences.setHomeLayout(current.blocks, if (visible) current.hidden - key else current.hidden + key) }
    }

    private companion object {
        const val STOP_TIMEOUT_MS = 5_000L
    }
}
