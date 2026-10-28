package app.pulse.feature.settings

import app.pulse.core.model.UserPreferences
import app.pulse.core.model.WatchStatus
import app.pulse.core.model.WatchSyncStatus

internal enum class SettingsTab { App, Watch }

internal enum class SettingsDialog { Theme, Language, Units, WeatherCity }

internal enum class BackupStatus { Exported, Imported, CsvImported, Failed }

internal data class SettingsUiState(
    val tab: SettingsTab = SettingsTab.App,
    val dialog: SettingsDialog? = null,
    val preferences: UserPreferences = UserPreferences(),
    val watch: WatchStatus? = null,
    val syncStatus: WatchSyncStatus = WatchSyncStatus.Idle,
    val backupStatus: BackupStatus? = null,
)
