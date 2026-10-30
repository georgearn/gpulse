package app.pulse.feature.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.pulse.core.data.repository.BackupRepository
import app.pulse.core.data.repository.UserPreferencesRepository
import app.pulse.core.data.repository.WatchRepository
import app.pulse.core.model.ColorPalette
import app.pulse.core.model.ThemeMode
import app.pulse.core.model.UnitSystem
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
internal class SettingsViewModel @Inject constructor(
    private val preferencesRepository: UserPreferencesRepository,
    private val backupRepository: BackupRepository,
    private val watchRepository: WatchRepository,
) : ViewModel(), SettingsActions {

    private val tab = MutableStateFlow(SettingsTab.App)
    private val dialog = MutableStateFlow<SettingsDialog?>(null)
    private val backupStatus = MutableStateFlow<BackupStatus?>(null)

    val uiState: StateFlow<SettingsUiState> = combine(
        combine(tab, dialog, backupStatus) { t, d, b -> Triple(t, d, b) },
        preferencesRepository.preferences,
        watchRepository.observeStatus(),
        watchRepository.observeSync(),
    ) { (selectedTab, openDialog, status), preferences, watch, sync ->
        SettingsUiState(selectedTab, openDialog, preferences, watch, sync, status)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), SettingsUiState())

    override fun onTabSelected(tab: SettingsTab) {
        this.tab.value = tab
    }

    override fun onOpenDialog(dialog: SettingsDialog) {
        this.dialog.value = dialog
    }

    override fun onDismissDialog() {
        dialog.value = null
    }

    override fun onThemeSelected(mode: ThemeMode) = update { preferencesRepository.setThemeMode(mode) }

    override fun onPaletteSelected(palette: ColorPalette) = update { preferencesRepository.setPalette(palette) }

    override fun onLanguageSelected(tag: String) = update { preferencesRepository.setLanguageTag(tag) }

    override fun onUnitsSelected(system: UnitSystem) = update { preferencesRepository.setUnitSystem(system) }

    override fun onBackupExport(uri: String) {
        viewModelScope.launch {
            backupStatus.value = if (backupRepository.exportTo(uri).isSuccess) BackupStatus.Exported else BackupStatus.Failed
        }
    }

    override fun onBackupImport(uri: String) {
        viewModelScope.launch {
            backupStatus.value = if (backupRepository.importFrom(uri).isSuccess) BackupStatus.Imported else BackupStatus.Failed
        }
    }

    override fun onGarminCsvImport(uri: String) {
        viewModelScope.launch {
            backupStatus.value = if (backupRepository.importGarminCsv(uri).isSuccess) BackupStatus.CsvImported else BackupStatus.Failed
        }
    }

    override fun onArchiveSyncedFilesChanged(enabled: Boolean) = update { preferencesRepository.setArchiveSyncedFiles(enabled) }

    override fun onAutoSyncChanged(enabled: Boolean) = update { preferencesRepository.setAutoSync(enabled) }

    override fun onForwardNotificationsChanged(enabled: Boolean) = update { preferencesRepository.setForwardNotifications(enabled) }

    override fun onWatchConnectionAlertsChanged(enabled: Boolean) = update { preferencesRepository.setWatchConnectionAlerts(enabled) }

    override fun onWeatherCityChanged(city: String) = update { preferencesRepository.setWeatherCity(city) }

    override fun onSyncNow() {
        viewModelScope.launch { watchRepository.sync() }
    }

    private fun update(block: suspend () -> Unit) {
        dialog.value = null
        viewModelScope.launch { block() }
    }

    private companion object {
        const val STOP_TIMEOUT_MS = 5_000L
    }
}
