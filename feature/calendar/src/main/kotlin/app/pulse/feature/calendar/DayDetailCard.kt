package app.pulse.feature.calendar

import app.pulse.core.designsystem.format.appLocale
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import app.pulse.core.designsystem.component.PulseCard
import app.pulse.core.designsystem.format.displayName
import app.pulse.core.designsystem.format.displayTitle
import app.pulse.core.designsystem.format.formatNumber
import app.pulse.core.designsystem.format.icon
import app.pulse.core.model.DayRecord
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

@Composable
internal fun DayDetailCard(state: CalendarUiState, onOpenWorkout: (String) -> Unit) {
    val locale = appLocale()
    val formatter = DateTimeFormatter.ofLocalizedDate(FormatStyle.FULL).withLocale(locale)
    val record = state.days[state.selectedDate]
    PulseCard(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(
                state.selectedDate.format(formatter).uppercase(),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (record == null) {
                Text(stringResource(R.string.calendar_no_data), style = MaterialTheme.typography.bodyMedium)
            } else {
                DayHeadline(record, state.mode)
                Text(
                    listOf(
                        stringResource(R.string.calendar_day_steps, formatNumber(record.steps)),
                        stringResource(R.string.calendar_day_floors, record.floors),
                        stringResource(R.string.calendar_day_stress, record.stress),
                    ).joinToString("  ·  "),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (state.selectedWorkouts.isEmpty()) {
                    Text(stringResource(R.string.calendar_no_workouts), style = MaterialTheme.typography.bodyMedium)
                }
                state.selectedWorkouts.forEach { workout ->
                    PulseCard(
                        modifier = Modifier.fillMaxWidth(),
                        onClick = { onOpenWorkout(workout.id) },
                        containerColor = MaterialTheme.colorScheme.surfaceContainer,
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Icon(workout.type.icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            Column(modifier = Modifier.weight(1f)) {
                                Text(workout.displayTitle(), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                Text(workout.effect.displayName(), style = MaterialTheme.typography.labelMedium)
                            }
                            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null, modifier = Modifier.size(20.dp))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DayHeadline(record: DayRecord, mode: CalendarMode) {
    val (headline, sub) = when (mode) {
        CalendarMode.Steps -> stringResource(R.string.calendar_day_steps, formatNumber(record.steps)) to
            stringResource(R.string.calendar_percent_of_goal, (record.progress(mode) * 100).toInt())
        CalendarMode.Floors -> stringResource(R.string.calendar_day_floors, record.floors) to
            stringResource(R.string.calendar_percent_of_goal, (record.progress(mode) * 100).toInt())
        CalendarMode.Stress -> stringResource(R.string.calendar_day_stress, record.stress) to
            stringResource(if (record.stress < CALM_STRESS) R.string.calendar_stress_calm else R.string.calendar_stress_moderate)
    }
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.Bottom) {
        Text(headline, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.ExtraBold)
        Text(sub, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

private const val CALM_STRESS = 30
