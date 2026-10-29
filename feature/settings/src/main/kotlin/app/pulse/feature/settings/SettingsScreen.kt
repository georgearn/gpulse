package app.pulse.feature.settings

import android.os.Build
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Cloud
import androidx.compose.material.icons.outlined.DarkMode
import androidx.compose.material.icons.outlined.Language
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.Straighten
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.pulse.core.designsystem.component.PulseSegmentedTabs
import app.pulse.core.designsystem.component.SettingsGroup
import app.pulse.core.designsystem.component.SettingsRow
import app.pulse.core.designsystem.component.SettingsSwitchRow
import app.pulse.core.model.ThemeMode
import app.pulse.core.model.UnitSystem

@Composable
fun SettingsRoute(
    onPairWatch: () -> Unit,
    onOpenWatchFiles: () -> Unit,
    onOpenWatchMenu: () -> Unit,
    onOpenNotificationApps: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val viewModel: SettingsViewModel = hiltViewModel()
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    // Settings always opens on the app settings; the watch tab is one tap away.
    LaunchedEffect(Unit) { viewModel.onTabSelected(SettingsTab.App) }
    SettingsContent(uiState, viewModel, onPairWatch, onOpenWatchFiles, onOpenWatchMenu, onOpenNotificationApps, modifier)
}

@Composable
internal fun SettingsContent(
    state: SettingsUiState,
    actions: SettingsActions,
    onPairWatch: () -> Unit,
    onOpenWatchFiles: () -> Unit,
    onOpenWatchMenu: () -> Unit,
    onOpenNotificationApps: () -> Unit,
    modifier: Modifier = Modifier,
) {
    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        item {
            Text(
                stringResource(R.string.settings_title),
                style = MaterialTheme.typography.headlineLarge,
            )
        }
        item {
            PulseSegmentedTabs(
                options = listOf(stringResource(R.string.settings_tab_app), stringResource(R.string.settings_tab_watch)),
                selectedIndex = state.tab.ordinal,
                onSelect = { actions.onTabSelected(SettingsTab.entries[it]) },
            )
        }
        when (state.tab) {
            SettingsTab.App -> appTab(state, actions, onOpenNotificationApps)
            SettingsTab.Watch -> watchTab(state, actions, onPairWatch, onOpenWatchFiles, onOpenWatchMenu)
        }
    }
    SettingsDialogs(state, actions)
}

private fun LazyListScope.appTab(state: SettingsUiState, actions: SettingsActions, onOpenNotificationApps: () -> Unit) {
    val prefs = state.preferences
    item { NotificationsGroup(state, actions, onOpenNotificationApps) }
    item {
        SettingsGroup(stringResource(R.string.settings_group_weather)) {
            SettingsRow(
                icon = Icons.Outlined.Cloud,
                title = stringResource(R.string.settings_weather_location),
                value = prefs.weatherCity.ifBlank { stringResource(R.string.settings_weather_watch_position) },
                onClick = { actions.onOpenDialog(SettingsDialog.WeatherCity) },
            )
        }
    }
    item {
        SettingsGroup(stringResource(R.string.settings_group_appearance)) {
            SettingsRow(
                icon = Icons.Outlined.DarkMode,
                title = stringResource(R.string.settings_theme),
                value = stringResource(themeLabel(prefs.themeMode)),
                onClick = { actions.onOpenDialog(SettingsDialog.Theme) },
            )
            SettingsSwitchRow(
                icon = Icons.Outlined.Palette,
                title = stringResource(R.string.settings_material_palette),
                supporting = stringResource(R.string.settings_material_palette_hint),
                checked = prefs.materialPalette,
                onCheckedChange = actions::onMaterialPaletteChanged,
            )
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                SettingsSwitchRow(
                    icon = Icons.Outlined.Palette,
                    title = stringResource(R.string.settings_wallpaper_colors),
                    supporting = stringResource(R.string.settings_wallpaper_colors_hint),
                    checked = prefs.useDynamicColor,
                    onCheckedChange = actions::onDynamicColorChanged,
                )
            }
            SettingsRow(
                icon = Icons.Outlined.Language,
                title = stringResource(R.string.settings_language),
                value = languageOptions.firstOrNull { it.tag == prefs.languageTag }?.nativeName
                    ?: stringResource(R.string.settings_language_system),
                onClick = { actions.onOpenDialog(SettingsDialog.Language) },
            )
            SettingsRow(
                icon = Icons.Outlined.Straighten,
                title = stringResource(R.string.settings_units),
                value = stringResource(unitsLabel(prefs.unitSystem)),
                onClick = { actions.onOpenDialog(SettingsDialog.Units) },
            )
        }
    }
    item { BackupGroup(state.backupStatus, actions) }
}

internal fun themeLabel(mode: ThemeMode): Int = when (mode) {
    ThemeMode.System -> R.string.settings_theme_system
    ThemeMode.Light -> R.string.settings_theme_light
    ThemeMode.Dark -> R.string.settings_theme_dark
}

internal fun unitsLabel(system: UnitSystem): Int = when (system) {
    UnitSystem.Metric -> R.string.settings_units_metric
    UnitSystem.Imperial -> R.string.settings_units_imperial
}

