package app.pulse.feature.device

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.pulse.core.data.repository.WatchMenuRepository
import app.pulse.core.model.MenuChange
import app.pulse.core.model.MenuPage
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

internal data class WatchMenuState(
    val loading: Boolean = true,
    val error: String? = null,
    val page: MenuPage? = null,
    /** True while a change is being sent, so the screen can dim and ignore taps. */
    val applying: Boolean = false,
    val refused: Boolean = false,
    /** True while the watch is ringing because the user asked to find it. */
    val finding: Boolean = false,
    val ecg: EcgState = EcgState.Unknown,
)

internal enum class EcgState { Unknown, Checking, Enabled, Disabled, NoAnswer, EnableRefused }

@HiltViewModel
internal class WatchMenuViewModel @Inject constructor(
    private val repository: WatchMenuRepository,
) : ViewModel() {

    private val trail = ArrayDeque<Int>()
    private val mutableState = MutableStateFlow(WatchMenuState())
    val state: StateFlow<WatchMenuState> = mutableState.asStateFlow()

    init {
        connect()
    }

    fun connect() {
        viewModelScope.launch {
            mutableState.value = WatchMenuState()
            trail.clear()
            repository.open()
                .onSuccess { load(null) }
                .onFailure { mutableState.value = WatchMenuState(loading = false, error = it.message ?: it.javaClass.simpleName) }
        }
    }

    fun open(compositionId: Int) {
        viewModelScope.launch { load(compositionId) }
    }

    /** Returns true when it went back inside the menu; false means the caller should leave the screen. */
    fun back(): Boolean {
        if (trail.size <= 1) return false
        trail.removeLast()
        viewModelScope.launch { load(trail.last(), pushed = true) }
        return true
    }

    fun checkEcg() {
        viewModelScope.launch {
            mutableState.update { it.copy(ecg = EcgState.Checking) }
            val answer = repository.ecgStatus().getOrNull()
            mutableState.update {
                it.copy(ecg = when (answer) {
                    1 -> EcgState.Enabled
                    0 -> EcgState.Disabled
                    else -> EcgState.NoAnswer
                })
            }
        }
    }

    fun enableEcg() {
        viewModelScope.launch {
            mutableState.update { it.copy(ecg = EcgState.Checking) }
            val status = repository.enableEcg().getOrNull()
            val after = if (status == 0) repository.ecgStatus().getOrNull() else null
            mutableState.update {
                it.copy(ecg = when {
                    after == 1 -> EcgState.Enabled
                    status == null -> EcgState.NoAnswer
                    else -> EcgState.EnableRefused
                })
            }
        }
    }

    fun findWatch(start: Boolean) {
        viewModelScope.launch {
            val accepted = repository.findWatch(start).getOrDefault(false)
            mutableState.update { it.copy(finding = accepted && start, refused = !accepted) }
        }
    }

    fun change(compositionId: Int, rowId: Int, change: MenuChange) {
        viewModelScope.launch {
            mutableState.update { it.copy(applying = true, refused = false) }
            val accepted = repository.change(compositionId, rowId, change).getOrDefault(false)
            val page = repository.page(compositionId).getOrNull()
            mutableState.update { it.copy(applying = false, refused = !accepted, page = page ?: it.page) }
        }
    }

    private suspend fun load(compositionId: Int?, pushed: Boolean = false) {
        mutableState.update { it.copy(loading = true, error = null) }
        repository.page(compositionId)
            .onSuccess { page ->
                if (!pushed && trail.lastOrNull() != page.compositionId) trail.addLast(page.compositionId)
                mutableState.value = WatchMenuState(loading = false, page = page)
            }
            .onFailure { mutableState.value = WatchMenuState(loading = false, error = it.message ?: it.javaClass.simpleName) }
    }

    override fun onCleared() {
        repository.close()
    }
}
