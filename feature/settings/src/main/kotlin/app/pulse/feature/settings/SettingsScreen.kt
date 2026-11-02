package app.pulse.feature.settings

import android.text.format.DateUtils
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.FileDownload
import androidx.compose.material.icons.outlined.FileUpload
import androidx.compose.material.icons.outlined.Key
import androidx.compose.material.icons.outlined.Language
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Straighten
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.runtime.Composable
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.LocalContext
import java.time.LocalDate
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.pulse.core.designsystem.component.ScreenHeader
import app.pulse.core.designsystem.component.SettingsGroup
import app.pulse.core.designsystem.component.SettingsRow
import app.pulse.core.model.ThemeMode
import app.pulse.core.model.UnitSystem

@Composable
fun SettingsRoute(onOpenConnection: () -> Unit, onOpenFeatures: () -> Unit, modifier: Modifier = Modifier) {
    val viewModel: SettingsViewModel = hiltViewModel()
    val state by viewModel.state.collectAsStateWithLifecycle()
    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(20.dp),
    ) {
        item { ScreenHeader(stringResource(R.string.settings_title)) }
        item { GarminGroup(state, viewModel, onOpenConnection, onOpenFeatures) }
        item {
            SettingsGroup(stringResource(R.string.settings_group_appearance)) {
                ThemeModePicker(state.preferences.themeMode, viewModel::onThemeSelected)
                PalettePicker(state.preferences.palette, viewModel::onPaletteSelected)
                SettingsRow(
                    icon = Icons.Outlined.Language,
                    title = stringResource(R.string.settings_language),
                    value = languageOptions.firstOrNull { it.tag == state.preferences.languageTag }?.nativeName ?: stringResource(R.string.settings_language_system),
                    onClick = { viewModel.onOpenDialog(SettingsDialog.Language) },
                )
                SettingsRow(
                    icon = Icons.Outlined.Straighten,
                    title = stringResource(R.string.settings_units),
                    value = stringResource(unitsLabel(state.preferences.unitSystem)),
                    onClick = { viewModel.onOpenDialog(SettingsDialog.Units) },
                )
            }
        }
        item {
            SettingsGroup(stringResource(R.string.settings_group_data)) {
                DataRows(state, viewModel)
                SettingsRow(
                    icon = Icons.Outlined.Delete,
                    title = stringResource(R.string.settings_clear_data),
                    supporting = stringResource(R.string.settings_clear_data_hint),
                    onClick = { viewModel.onOpenDialog(SettingsDialog.ClearData) },
                )
            }
        }
    }
    SettingsDialogs(state, viewModel)
}

@Composable
private fun GarminGroup(state: SettingsUiState, viewModel: SettingsViewModel, onOpenConnection: () -> Unit, onOpenFeatures: () -> Unit) {
    val left = state.keyDaysLeft
    val connection = when {
        !state.hasKey -> stringResource(R.string.settings_connection_none)
        state.keyRejected -> stringResource(R.string.settings_connection_rejected)
        left != null && left < 0 -> stringResource(R.string.settings_connection_expired)
        left != null -> stringResource(R.string.settings_connection_ok, left)
        else -> stringResource(R.string.settings_connection_none)
    }
    val updated = state.status.lastSuccessMillis?.let {
        stringResource(R.string.settings_refresh_updated, DateUtils.getRelativeTimeSpanString(it, System.currentTimeMillis(), DateUtils.MINUTE_IN_MILLIS))
    } ?: stringResource(R.string.settings_refresh_never)
    SettingsGroup(stringResource(R.string.settings_group_garmin)) {
        SettingsRow(Icons.Outlined.Key, stringResource(R.string.settings_connection), supporting = connection, onClick = onOpenConnection)
        SettingsRow(
            Icons.Outlined.Tune,
            stringResource(R.string.settings_features),
            supporting = stringResource(R.string.settings_features_value, state.preferences.healthFeatures.size, state.preferences.sportGroups.size),
            onClick = onOpenFeatures,
        )
        SettingsRow(
            Icons.Outlined.Refresh,
            stringResource(if (state.status.running) R.string.settings_refresh_running else R.string.settings_refresh),
            supporting = updated,
            onClick = if (state.status.running) null else viewModel::onRefresh,
        )
    }
}

internal fun themeLabel(mode: ThemeMode): Int = when (mode) {
    ThemeMode.System -> R.string.settings_theme_system
    ThemeMode.Light -> R.string.settings_theme_light
    ThemeMode.Dark -> R.string.settings_theme_dark
}

internal fun unitsLabel(system: UnitSystem?): Int = when (system) {
    null -> R.string.settings_units_account
    UnitSystem.Metric -> R.string.settings_units_metric
    UnitSystem.Imperial -> R.string.settings_units_imperial
}

/** Saving the fetched data to a file of the user's choice, and loading such a file back. */
@Composable
private fun DataRows(state: SettingsUiState, viewModel: SettingsViewModel) {
    val context = LocalContext.current
    val save = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/zip")) { uri ->
        if (uri != null) viewModel.onExport { context.contentResolver.openOutputStream(uri) }
    }
    val load = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) viewModel.onImport { context.contentResolver.openInputStream(uri) }
    }
    SettingsRow(
        icon = Icons.Outlined.FileDownload,
        title = stringResource(R.string.settings_save_data),
        supporting = state.notice?.takeIf { it == DataNotice.Saved || it == DataNotice.SaveFailed }?.let { stringResource(noticeText(it)) }
            ?: stringResource(R.string.settings_save_data_hint),
        onClick = { save.launch("pulse-garmin-data-${LocalDate.now()}.zip") },
    )
    SettingsRow(
        icon = Icons.Outlined.FileUpload,
        title = stringResource(R.string.settings_load_data),
        supporting = state.notice?.takeIf { it == DataNotice.Loaded || it == DataNotice.LoadFailed }?.let { stringResource(noticeText(it)) }
            ?: stringResource(R.string.settings_load_data_hint),
        onClick = { load.launch(arrayOf("application/zip", "application/octet-stream", "*/*")) },
    )
}

private fun noticeText(notice: DataNotice): Int = when (notice) {
    DataNotice.Saved -> R.string.settings_notice_saved
    DataNotice.Loaded -> R.string.settings_notice_loaded
    DataNotice.SaveFailed -> R.string.settings_notice_save_failed
    DataNotice.LoadFailed -> R.string.settings_notice_load_failed
}
