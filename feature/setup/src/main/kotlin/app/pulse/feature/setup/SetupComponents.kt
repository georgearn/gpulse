package app.pulse.feature.setup

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Key
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedSecureTextField
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.snapshotFlow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import app.pulse.core.designsystem.component.SettingsGroup
import app.pulse.core.designsystem.component.SettingsSwitchRow
import app.pulse.core.designsystem.format.icon
import app.pulse.core.designsystem.format.labelRes
import app.pulse.core.model.HealthFeature
import app.pulse.core.model.SportGroup

internal enum class KeyProblem { Rejected, Offline, Failed }

private val EXPIRY_CHOICES = listOf(
    30 to R.string.setup_expiry_30,
    90 to R.string.setup_expiry_90,
    180 to R.string.setup_expiry_180,
    365 to R.string.setup_expiry_365,
)

/** The key field and the expiry the user chose when creating it; shared by first setup and key replacement. */
@Composable
internal fun KeyEntryForm(
    key: String,
    onKeyChange: (String) -> Unit,
    expiryDays: Int,
    onExpiryChange: (Int) -> Unit,
    problem: KeyProblem?,
    enabled: Boolean,
    submitLabel: String,
    onSubmit: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        // State-based field: Compose's current text API, with the key hidden and a built-in reveal toggle. The form still
        // takes and reports a plain string, so the screens that use it are unchanged.
        val keyState = rememberTextFieldState(key)
        LaunchedEffect(keyState) { snapshotFlow { keyState.text.toString() }.collect(onKeyChange) }
        LaunchedEffect(key) { if (keyState.text.toString() != key) keyState.setTextAndPlaceCursorAtEnd(key) }
        OutlinedSecureTextField(
            state = keyState,
            label = { Text(stringResource(R.string.setup_key_label)) },
            leadingIcon = { androidx.compose.material3.Icon(Icons.Outlined.Key, contentDescription = null) },
            enabled = enabled,
            isError = problem != null,
            supportingText = problem?.let { { Text(stringResource(it.messageRes())) } },
            modifier = Modifier.fillMaxWidth(),
        )
        Text(stringResource(R.string.setup_expiry_title), style = MaterialTheme.typography.titleMedium)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            EXPIRY_CHOICES.forEach { (days, label) ->
                FilterChip(
                    selected = expiryDays == days,
                    onClick = { onExpiryChange(days) },
                    label = { Text(stringResource(label)) },
                    enabled = enabled,
                )
            }
        }
        Text(
            stringResource(R.string.setup_expiry_hint),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Button(shape = MaterialTheme.shapes.small, onClick = onSubmit, enabled = enabled && key.isNotBlank(), modifier = Modifier.fillMaxWidth()) { Text(submitLabel) }
    }
}

private fun KeyProblem.messageRes(): Int = when (this) {
    KeyProblem.Rejected -> R.string.setup_error_rejected
    KeyProblem.Offline -> R.string.setup_error_offline
    KeyProblem.Failed -> R.string.setup_error_failed
}

/**
 * The switches for what the app shows. With [dataFound] set (right after connecting) each row says whether Garmin had
 * anything for it.
 */
@Composable
internal fun FeaturePicker(
    health: Set<HealthFeature>,
    sports: Set<SportGroup>,
    dataFound: Set<HealthFeature>?,
    workoutCounts: Map<SportGroup, Int>?,
    onHealth: (HealthFeature, Boolean) -> Unit,
    onSport: (SportGroup, Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(20.dp)) {
        SettingsGroup(stringResource(R.string.setup_health_group)) {
            HealthFeature.entries.forEach { feature ->
                SettingsSwitchRow(
                    icon = feature.icon,
                    title = stringResource(feature.labelRes),
                    supporting = dataFound?.let { stringResource(if (feature in it) R.string.setup_data_found else R.string.setup_no_data) },
                    checked = feature in health,
                    onCheckedChange = { onHealth(feature, it) },
                )
            }
        }
        Text(
            stringResource(R.string.setup_activity_always),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 4.dp),
        )
        SettingsGroup(stringResource(R.string.setup_workouts_group)) {
            SportGroup.entries.forEach { sport ->
                SettingsSwitchRow(
                    icon = sport.icon,
                    title = stringResource(sport.labelRes),
                    supporting = workoutCounts?.let { counts -> stringResource(R.string.setup_workout_count, counts[sport] ?: 0) },
                    checked = sport in sports,
                    onCheckedChange = { onSport(sport, it) },
                )
            }
        }
    }
}
