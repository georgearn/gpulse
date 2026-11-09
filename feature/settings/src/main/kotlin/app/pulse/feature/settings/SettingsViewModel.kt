package app.pulse.feature.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.pulse.core.data.repository.GarminAccess
import app.pulse.core.data.repository.GarminRepository
import app.pulse.core.data.repository.RefreshProblem
import app.pulse.core.data.repository.RefreshStatus
import app.pulse.core.data.repository.UserPreferencesRepository
import app.pulse.core.model.ColorPalette
import app.pulse.core.model.ThemeMode
import app.pulse.core.model.UnitSystem
import app.pulse.core.model.UserPreferences
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import javax.inject.Inject

internal enum class SettingsDialog { Language, Units, MinHeartRate, ClearData }

internal enum class DataNotice { Saved, Loaded, SaveFailed, LoadFailed }

internal data class SettingsUiState(
    val preferences: UserPreferences = UserPreferences(),
    val status: RefreshStatus = RefreshStatus(),
    val hasKey: Boolean = false,
    val keyDaysLeft: Int? = null,
    val dialog: SettingsDialog? = null,
    val notice: DataNotice? = null,
) {
    val keyRejected: Boolean get() = status.problem == RefreshProblem.KeyRejected
}

@HiltViewModel
internal class SettingsViewModel @Inject constructor(
    private val preferences: UserPreferencesRepository,
    private val repository: GarminRepository,
    private val access: GarminAccess,
) : ViewModel() {
    private val dialog = MutableStateFlow<SettingsDialog?>(null)
    private val notice = MutableStateFlow<DataNotice?>(null)

    val state: StateFlow<SettingsUiState> = combine(preferences.preferences, repository.status, dialog, notice) { prefs, status, dialog, notice ->
        SettingsUiState(
            preferences = prefs,
            status = status,
            hasKey = access.hasKey(),
            keyDaysLeft = prefs.keyExpiresOn?.let { ChronoUnit.DAYS.between(LocalDate.now(), it).toInt() },
            dialog = dialog,
            notice = notice,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), SettingsUiState())

    fun onThemeSelected(mode: ThemeMode) = launch { preferences.setThemeMode(mode) }

    fun onPaletteSelected(palette: ColorPalette) = launch { preferences.setPalette(palette) }

    fun onLanguageSelected(tag: String) {
        dialog.value = null
        launch { preferences.setLanguageTag(tag) }
    }

    fun onUnitsSelected(key: String) {
        dialog.value = null
        launch { preferences.setUnitSystem(UnitSystem.entries.firstOrNull { it.name == key }) }
    }

    fun onMinHeartRateSelected(key: String) {
        dialog.value = null
        launch { preferences.setMinHeartRate(key.toIntOrNull()) }
    }

    fun onRefresh() = launch { repository.refresh() }

    fun onClearData() {
        dialog.value = null
        launch {
            repository.clear()
            repository.refresh()
        }
    }

    /** Writes the fetched data into the file the user picked; [open] gives the stream for it. */
    fun onExport(open: () -> java.io.OutputStream?) = launch {
        val saved = runCatching { open()?.use { repository.exportData(it) } != null }.getOrDefault(false)
        notice.value = if (saved) DataNotice.Saved else DataNotice.SaveFailed
    }

    /** Replaces the stored data with the file the user picked. */
    fun onImport(open: () -> java.io.InputStream?) = launch {
        val loaded = runCatching { open()?.use { repository.importData(it) } == true }.getOrDefault(false)
        notice.value = if (loaded) DataNotice.Loaded else DataNotice.LoadFailed
    }

    fun onOpenDialog(next: SettingsDialog) = dialog.update { next }

    fun onDismissDialog() = dialog.update { null }

    private fun launch(block: suspend () -> Unit) {
        viewModelScope.launch { block() }
    }

    private companion object {
        const val STOP_TIMEOUT_MS = 5_000L
    }
}
