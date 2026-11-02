package app.pulse.feature.setup

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.pulse.core.data.repository.ConnectResult
import app.pulse.core.data.repository.GarminAccess
import app.pulse.core.data.repository.GarminRepository
import app.pulse.core.data.repository.RefreshProblem
import app.pulse.core.data.repository.UserPreferencesRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import javax.inject.Inject

internal data class ConnectionUiState(
    val hasKey: Boolean = false,
    val rejected: Boolean = false,
    val expiresOn: LocalDate? = null,
    val daysLeft: Int? = null,
    /** How much of the key's life is left, from 1 when it was added to 0 on the day it expires. */
    val keyLifeLeft: Float = 0f,
    val key: String = "",
    val expiryDays: Int = DEFAULT_EXPIRY_DAYS,
    val problem: KeyProblem? = null,
    val busy: Boolean = false,
    val saved: Boolean = false,
)

private data class Form(val key: String = "", val expiryDays: Int = DEFAULT_EXPIRY_DAYS, val problem: KeyProblem? = null, val busy: Boolean = false, val saved: Boolean = false)

@HiltViewModel
internal class ConnectionViewModel @Inject constructor(
    private val access: GarminAccess,
    private val repository: GarminRepository,
    preferences: UserPreferencesRepository,
) : ViewModel() {
    private val form = MutableStateFlow(Form())

    val state: StateFlow<ConnectionUiState> = combine(preferences.preferences, repository.status, form) { prefs, status, form ->
        val expiresOn = prefs.keyExpiresOn
        val daysLeft = expiresOn?.let { ChronoUnit.DAYS.between(LocalDate.now(), it).toInt() }
        ConnectionUiState(
            hasKey = access.hasKey(),
            rejected = status.problem == RefreshProblem.KeyRejected,
            expiresOn = expiresOn,
            daysLeft = daysLeft,
            keyLifeLeft = daysLeft?.let { (it.toFloat() / DEFAULT_EXPIRY_DAYS).coerceIn(0f, 1f) } ?: 0f,
            key = form.key,
            expiryDays = form.expiryDays,
            problem = form.problem,
            busy = form.busy,
            saved = form.saved,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), ConnectionUiState())

    fun onKeyChange(key: String) = form.update { it.copy(key = key.trim(), problem = null, saved = false) }

    fun onExpiryChange(days: Int) = form.update { it.copy(expiryDays = days, saved = false) }

    fun onReplace() {
        val current = form.value
        if (current.key.isBlank()) return
        form.update { it.copy(busy = true, problem = null) }
        viewModelScope.launch {
            val result = access.connect(current.key, LocalDate.now().plusDays(current.expiryDays.toLong()))
            if (result == ConnectResult.Connected) {
                form.value = Form(saved = true)
                repository.refresh()
            } else {
                form.update {
                    it.copy(
                        busy = false,
                        problem = when (result) {
                            ConnectResult.KeyRejected -> KeyProblem.Rejected
                            ConnectResult.Offline -> KeyProblem.Offline
                            else -> KeyProblem.Failed
                        },
                    )
                }
            }
        }
    }

    fun onDisconnect(done: () -> Unit) {
        viewModelScope.launch {
            access.disconnect()
            done()
        }
    }

    private companion object {
        const val STOP_TIMEOUT_MS = 5_000L
    }
}
