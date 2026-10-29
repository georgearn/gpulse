package app.pulse.feature.settings

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import app.pulse.core.model.ThemeMode
import app.pulse.core.model.UnitSystem

private data class Choice(val key: String, val label: String)

@Composable
internal fun SettingsDialogs(state: SettingsUiState, actions: SettingsActions) {
    val prefs = state.preferences
    when (state.dialog) {
        SettingsDialog.Theme -> ChoiceDialog(
            title = stringResource(R.string.settings_theme),
            choices = ThemeMode.entries.map { Choice(it.name, stringResource(themeLabel(it))) },
            selectedKey = prefs.themeMode.name,
            onSelect = { actions.onThemeSelected(ThemeMode.valueOf(it)) },
            onDismiss = actions::onDismissDialog,
        )
        SettingsDialog.Units -> ChoiceDialog(
            title = stringResource(R.string.settings_units),
            choices = UnitSystem.entries.map { Choice(it.name, stringResource(unitsLabel(it))) },
            selectedKey = prefs.unitSystem.name,
            onSelect = { actions.onUnitsSelected(UnitSystem.valueOf(it)) },
            onDismiss = actions::onDismissDialog,
        )
        SettingsDialog.Language -> ChoiceDialog(
            title = stringResource(R.string.settings_language),
            choices = listOf(Choice("", stringResource(R.string.settings_language_system))) +
                languageOptions.map { Choice(it.tag, it.nativeName) },
            selectedKey = prefs.languageTag,
            onSelect = actions::onLanguageSelected,
            onDismiss = actions::onDismissDialog,
        )
        SettingsDialog.WeatherCity -> WeatherCityDialog(
            current = prefs.weatherCity,
            onSave = actions::onWeatherCityChanged,
            onDismiss = actions::onDismissDialog,
        )
        null -> Unit
    }
}

/** Which place's weather goes to the watch: a typed city, or empty to follow the watch's own position. */
@Composable
private fun WeatherCityDialog(current: String, onSave: (String) -> Unit, onDismiss: () -> Unit) {
    var city by remember { mutableStateOf(current) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.settings_weather_location)) },
        text = {
            Column {
                Text(stringResource(R.string.settings_weather_location_help))
                OutlinedTextField(
                    value = city,
                    onValueChange = { city = it },
                    singleLine = true,
                    label = { Text(stringResource(R.string.settings_weather_city)) },
                    modifier = Modifier.fillMaxWidth().padding(top = 12.dp),
                )
            }
        },
        confirmButton = {
            TextButton(onClick = { onSave(city) }) { Text(stringResource(R.string.settings_weather_save)) }
        },
        dismissButton = {
            TextButton(onClick = { onSave("") }) { Text(stringResource(R.string.settings_weather_use_watch)) }
        },
    )
}

@Composable
private fun ChoiceDialog(
    title: String,
    choices: List<Choice>,
    selectedKey: String,
    onSelect: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(Modifier.selectableGroup()) {
                choices.forEach { choice ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .selectable(selected = choice.key == selectedKey, role = Role.RadioButton, onClick = { onSelect(choice.key) })
                            .padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        RadioButton(selected = choice.key == selectedKey, onClick = null)
                        Text(choice.label, modifier = Modifier.padding(start = 16.dp))
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.settings_dialog_close)) }
        },
    )
}
