package app.pulse.feature.settings

import androidx.compose.runtime.Stable
import app.pulse.core.model.ColorPalette
import app.pulse.core.model.ThemeMode
import app.pulse.core.model.UnitSystem

@Stable
internal interface SettingsActions {
    fun onTabSelected(tab: SettingsTab)
    fun onOpenDialog(dialog: SettingsDialog)
    fun onDismissDialog()
    fun onThemeSelected(mode: ThemeMode)
    fun onPaletteSelected(palette: ColorPalette)
    fun onLanguageSelected(tag: String)
    fun onUnitsSelected(system: UnitSystem)
    fun onBackupExport(uri: String)
    fun onBackupImport(uri: String)
    fun onGarminCsvImport(uri: String)
    fun onSyncNow()
    fun onAutoSyncChanged(enabled: Boolean)
    fun onArchiveSyncedFilesChanged(enabled: Boolean)
    fun onForwardNotificationsChanged(enabled: Boolean)

    fun onWatchConnectionAlertsChanged(enabled: Boolean)

    /** Empty to send the weather of the position the watch reports. */
    fun onWeatherCityChanged(city: String)
}
