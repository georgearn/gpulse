package app.pulse.feature.training

import app.pulse.core.designsystem.format.appLocale
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import app.pulse.core.designsystem.component.PulseCard
import app.pulse.core.designsystem.format.displayName
import app.pulse.core.model.WorkoutType
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

@Composable
fun LogWorkoutRoute(onClose: () -> Unit, modifier: Modifier = Modifier) {
    val viewModel: LogWorkoutViewModel = hiltViewModel()
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(Unit) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            viewModel.effects.collect { effect ->
                when (effect) {
                    LogWorkoutEffect.Saved -> onClose()
                }
            }
        }
    }
    LogWorkoutContent(state, viewModel, onClose, modifier)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun LogWorkoutContent(
    state: LogWorkoutUiState,
    actions: LogWorkoutActions,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val locale = appLocale()
    var showDatePicker by remember { mutableStateOf(false) }
    var showTimePicker by remember { mutableStateOf(false) }
    Column(
        modifier = modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onClose) { Icon(Icons.Filled.Close, contentDescription = stringResource(R.string.log_cancel)) }
            Text(stringResource(R.string.log_title), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.ExtraBold)
        }
        Text(stringResource(R.string.log_hint), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            WorkoutType.entries.forEach { type ->
                FilterChip(selected = type == state.type, onClick = { actions.onTypeSelected(type) }, label = { Text(type.displayName()) })
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            OutlinedButton(onClick = { showDatePicker = true }, modifier = Modifier.weight(1f)) {
                Text(state.date.format(DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).withLocale(locale)))
            }
            OutlinedButton(onClick = { showTimePicker = true }, modifier = Modifier.weight(1f)) {
                Text(state.time.format(DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT).withLocale(locale)))
            }
        }
        NumberField(state.durationMinutes, actions::onDurationChanged, stringResource(R.string.log_duration), KeyboardType.Number)
        NumberField(state.distanceKm, actions::onDistanceChanged, stringResource(R.string.log_distance), KeyboardType.Decimal)
        NumberField(state.heartRate, actions::onHeartRateChanged, stringResource(R.string.log_heart_rate), KeyboardType.Number)
        EffortPicker(state.effort, actions::onEffortChanged)
        OutlinedTextField(
            value = state.notes,
            onValueChange = actions::onNotesChanged,
            label = { Text(stringResource(R.string.log_notes)) },
            modifier = Modifier.fillMaxWidth(),
            minLines = 2,
        )
        state.toInput()?.let { input -> ImpactCard(input.estimatedLoad) }
        Button(onClick = actions::onSave, enabled = state.canSave, modifier = Modifier.fillMaxWidth()) {
            Text(stringResource(R.string.log_save))
        }
    }
    if (showDatePicker) {
        LogDatePicker(state.date, onPicked = { actions.onDateSelected(it); showDatePicker = false }, onDismiss = { showDatePicker = false })
    }
    if (showTimePicker) {
        LogTimePicker(state.time, onPicked = { actions.onTimeSelected(it); showTimePicker = false }, onDismiss = { showTimePicker = false })
    }
}

@Composable
private fun NumberField(value: String, onChange: (String) -> Unit, label: String, keyboard: KeyboardType) {
    OutlinedTextField(
        value = value,
        onValueChange = onChange,
        label = { Text(label) },
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = keyboard),
        modifier = Modifier.fillMaxWidth(),
    )
}

@Composable
private fun EffortPicker(effort: Int, onChange: (Int) -> Unit) {
    val labelRes = when (effort) {
        1, 2 -> R.string.effort_very_easy
        3, 4 -> R.string.effort_easy
        5, 6 -> R.string.effort_moderate
        7, 8 -> R.string.effort_hard
        else -> R.string.effort_all_out
    }
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(stringResource(R.string.log_effort), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
            Text("$effort · " + stringResource(labelRes), style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
        }
        Slider(value = effort.toFloat(), onValueChange = { onChange(it.toInt()) }, valueRange = 1f..10f, steps = 8)
    }
}

@Composable
private fun ImpactCard(load: Int) {
    PulseCard(
        modifier = Modifier.fillMaxWidth(),
        containerColor = MaterialTheme.colorScheme.primaryContainer,
        contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
    ) {
        Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(stringResource(R.string.log_impact).uppercase(), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
            Text(stringResource(R.string.log_impact_value, load), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.ExtraBold)
            Text(stringResource(R.string.log_impact_hint), style = MaterialTheme.typography.bodyMedium)
        }
    }
}
