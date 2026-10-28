package app.pulse.feature.training

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import app.pulse.core.designsystem.format.displayName
import app.pulse.core.model.WorkoutDetail
import app.pulse.core.model.WorkoutEdit
import app.pulse.core.model.WorkoutType
import java.time.Instant
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.roundToInt

private const val SECONDS_PER_HOUR = 3_600
private const val SECONDS_PER_MINUTE = 60
private const val METERS_PER_KM = 1_000.0
private val DATE_FORMAT = DateTimeFormatter.ofPattern("d MMM yyyy", Locale.ENGLISH)

/**
 * What the original's Edit Activity offers: the name, the type, when the workout started, how long it took, the
 * distance, the calories and a note, plus putting it back as the watch recorded it, and deleting it. The changes stay
 * on this phone; the watch's record is not touched.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun EditWorkoutDialog(
    detail: WorkoutDetail,
    onSave: (WorkoutEdit) -> Unit,
    onReset: () -> Unit,
    onDelete: () -> Unit,
    onDismiss: () -> Unit,
) {
    val workout = detail.workout
    var title by remember(workout.id) { mutableStateOf(workout.title) }
    var type by remember(workout.id) { mutableStateOf(workout.type) }
    var date by remember(workout.id) { mutableStateOf(workout.startedAt.toLocalDate()) }
    var time by remember(workout.id) { mutableStateOf(workout.startedAt.toLocalTime().withSecond(0).withNano(0)) }
    var hours by remember(workout.id) { mutableStateOf((workout.durationSeconds / SECONDS_PER_HOUR).toString()) }
    var minutes by remember(workout.id) { mutableStateOf((workout.durationSeconds % SECONDS_PER_HOUR / SECONDS_PER_MINUTE).toString()) }
    var seconds by remember(workout.id) { mutableStateOf((workout.durationSeconds % SECONDS_PER_MINUTE).toString()) }
    var distance by remember(workout.id) {
        mutableStateOf(workout.distanceMeters?.let { String.format(Locale.US, "%.2f", it / METERS_PER_KM) }.orEmpty())
    }
    var calories by remember(workout.id) { mutableStateOf(detail.calories?.toString().orEmpty()) }
    var note by remember(workout.id) { mutableStateOf(workout.note) }
    var pickingDate by remember { mutableStateOf(false) }
    var pickingTime by remember { mutableStateOf(false) }
    var confirmingDelete by remember { mutableStateOf(false) }

    val durationSeconds = (hours.toIntOrNull() ?: 0) * SECONDS_PER_HOUR + (minutes.toIntOrNull() ?: 0) * SECONDS_PER_MINUTE + (seconds.toIntOrNull() ?: 0)
    val distanceMeters = distance.replace(',', '.').toDoubleOrNull()?.let { (it * METERS_PER_KM).roundToInt() }
    val valid = durationSeconds > 0 && (distance.isBlank() || distanceMeters != null)

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.edit_title)) },
        text = {
            Column(modifier = Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(title, { title = it }, label = { Text(stringResource(R.string.edit_name)) }, singleLine = true, modifier = Modifier.fillMaxWidth())
                Text(stringResource(R.string.edit_type), style = MaterialTheme.typography.labelMedium)
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(WorkoutType.entries) { option ->
                        FilterChip(selected = option == type, onClick = { type = option }, label = { Text(option.displayName()) })
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = { pickingDate = true }) { Text(date.format(DATE_FORMAT)) }
                    OutlinedButton(onClick = { pickingTime = true }) { Text(String.format(Locale.US, "%02d:%02d", time.hour, time.minute)) }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    NumberField(hours, { hours = it }, stringResource(R.string.edit_hours), Modifier.weight(1f))
                    NumberField(minutes, { minutes = it }, stringResource(R.string.edit_minutes), Modifier.weight(1f))
                    NumberField(seconds, { seconds = it }, stringResource(R.string.edit_seconds), Modifier.weight(1f))
                }
                NumberField(distance, { distance = it }, stringResource(R.string.edit_distance), Modifier.fillMaxWidth(), decimal = true)
                NumberField(calories, { calories = it }, stringResource(R.string.edit_calories), Modifier.fillMaxWidth())
                OutlinedTextField(note, { note = it }, label = { Text(stringResource(R.string.edit_note)) }, modifier = Modifier.fillMaxWidth(), minLines = 2)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (workout.edited) TextButton(onClick = onReset) { Text(stringResource(R.string.edit_reset)) }
                    TextButton(onClick = { confirmingDelete = true }) { Text(stringResource(R.string.edit_delete), color = MaterialTheme.colorScheme.error) }
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = valid,
                onClick = {
                    onSave(
                        WorkoutEdit(
                            title = title.trim(),
                            type = type,
                            startedAt = LocalDateTime.of(date, time),
                            durationSeconds = durationSeconds,
                            distanceMeters = distanceMeters,
                            calories = calories.toIntOrNull(),
                            note = note.trim(),
                        ),
                    )
                },
            ) { Text(stringResource(R.string.edit_save)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.edit_cancel)) } },
    )

    if (pickingDate) {
        val state = rememberDatePickerState(initialSelectedDateMillis = date.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli())
        DatePickerDialog(
            onDismissRequest = { pickingDate = false },
            confirmButton = {
                TextButton(onClick = {
                    state.selectedDateMillis?.let { date = Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate() }
                    pickingDate = false
                }) { Text(stringResource(R.string.edit_ok)) }
            },
            dismissButton = { TextButton(onClick = { pickingDate = false }) { Text(stringResource(R.string.edit_cancel)) } },
        ) { DatePicker(state) }
    }
    if (pickingTime) {
        val state = rememberTimePickerState(initialHour = time.hour, initialMinute = time.minute, is24Hour = true)
        AlertDialog(
            onDismissRequest = { pickingTime = false },
            text = { TimePicker(state) },
            confirmButton = {
                TextButton(onClick = {
                    time = LocalTime.of(state.hour, state.minute)
                    pickingTime = false
                }) { Text(stringResource(R.string.edit_ok)) }
            },
            dismissButton = { TextButton(onClick = { pickingTime = false }) { Text(stringResource(R.string.edit_cancel)) } },
        )
    }
    if (confirmingDelete) {
        AlertDialog(
            onDismissRequest = { confirmingDelete = false },
            title = { Text(stringResource(R.string.edit_delete_title)) },
            text = { Text(stringResource(R.string.edit_delete_message)) },
            confirmButton = { TextButton(onClick = onDelete) { Text(stringResource(R.string.edit_delete), color = MaterialTheme.colorScheme.error) } },
            dismissButton = { TextButton(onClick = { confirmingDelete = false }) { Text(stringResource(R.string.edit_cancel)) } },
        )
    }
}

@Composable
private fun NumberField(value: String, onChange: (String) -> Unit, label: String, modifier: Modifier, decimal: Boolean = false) {
    OutlinedTextField(
        value = value,
        onValueChange = { onChange(it.filter { c -> c.isDigit() || (decimal && (c == '.' || c == ',')) }) },
        label = { Text(label) },
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = if (decimal) KeyboardType.Decimal else KeyboardType.Number),
        modifier = modifier,
    )
}
