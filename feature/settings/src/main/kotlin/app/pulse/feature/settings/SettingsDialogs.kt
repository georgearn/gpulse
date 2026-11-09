package app.pulse.feature.settings

import app.pulse.core.designsystem.theme.onAccent
import app.pulse.core.designsystem.theme.accent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import app.pulse.core.model.UnitSystem

private data class Choice(val key: String, val label: String)

private const val FOLLOW_ACCOUNT = "account"

private val MIN_HEART_RATE_OPTIONS = listOf(40, 45, 50, 55, 60)

@Composable
internal fun SettingsDialogs(state: SettingsUiState, actions: SettingsViewModel) {
    val prefs = state.preferences
    when (state.dialog) {
        SettingsDialog.Units -> ChoiceDialog(
            title = stringResource(R.string.settings_units),
            choices = listOf(Choice(FOLLOW_ACCOUNT, stringResource(unitsLabel(null)))) +
                UnitSystem.entries.map { Choice(it.name, stringResource(unitsLabel(it))) },
            selectedKey = prefs.unitSystem?.name ?: FOLLOW_ACCOUNT,
            onSelect = actions::onUnitsSelected,
            onDismiss = actions::onDismissDialog,
        )
        SettingsDialog.MinHeartRate -> ChoiceDialog(
            title = stringResource(R.string.settings_min_hr),
            choices = listOf(Choice("", stringResource(R.string.settings_min_hr_off))) + MIN_HEART_RATE_OPTIONS.map { Choice(it.toString(), stringResource(R.string.settings_min_hr_option, it)) },
            selectedKey = prefs.minHeartRate?.toString() ?: "",
            onSelect = actions::onMinHeartRateSelected,
            onDismiss = actions::onDismissDialog,
        )
        SettingsDialog.Language -> ChoiceDialog(
            title = stringResource(R.string.settings_language),
            choices = listOf(Choice("", stringResource(R.string.settings_language_system))) + languageOptions.map { Choice(it.tag, it.nativeName) },
            selectedKey = prefs.languageTag,
            onSelect = actions::onLanguageSelected,
            onDismiss = actions::onDismissDialog,
        )
        SettingsDialog.ClearData -> AlertDialog(
            onDismissRequest = actions::onDismissDialog,
            title = { Text(stringResource(R.string.settings_clear_title)) },
            text = { Text(stringResource(R.string.settings_clear_data_hint)) },
            confirmButton = { TextButton(onClick = actions::onClearData) { Text(stringResource(R.string.settings_clear_confirm)) } },
            dismissButton = { TextButton(onClick = actions::onDismissDialog) { Text(stringResource(R.string.settings_cancel)) } },
        )
        null -> Unit
    }
}

@Composable
private fun ChoiceDialog(title: String, choices: List<Choice>, selectedKey: String, onSelect: (String) -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(Modifier.selectableGroup()) {
                choices.forEach { choice ->
                    val selected = choice.key == selectedKey
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .selectable(selected = selected, role = Role.RadioButton, onClick = { onSelect(choice.key) })
                            .heightIn(min = 48.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(Modifier.width(3.dp).height(24.dp).background(if (selected) MaterialTheme.accent else Color.Transparent))
                        Text(
                            choice.label,
                            style = MaterialTheme.typography.bodyLarge,
                            color = if (selected) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.weight(1f).padding(start = 16.dp),
                        )
                        if (selected) Icon(Icons.Outlined.Check, contentDescription = null, modifier = Modifier.size(20.dp))
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.settings_dialog_close)) } },
    )
}
