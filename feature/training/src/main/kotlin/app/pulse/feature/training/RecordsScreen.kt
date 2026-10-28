package app.pulse.feature.training

import app.pulse.core.designsystem.format.appLocale
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.pulse.core.designsystem.component.PulseCard
import app.pulse.core.designsystem.component.StatusPill
import app.pulse.core.designsystem.format.formatClock
import app.pulse.core.designsystem.format.formatDecimal
import app.pulse.core.designsystem.format.formatNumber
import app.pulse.core.model.PersonalRecord
import app.pulse.core.model.RecordKind
import app.pulse.core.model.RecordSport
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

@Composable
internal fun RecordsTab(modifier: Modifier = Modifier) {
    val viewModel: RecordsViewModel = hiltViewModel()
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        state.newest?.let { record -> item { NewestRecordCard(record) } }
        item {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(RecordSport.entries) { sport ->
                    FilterChip(
                        selected = sport == state.sport,
                        onClick = { viewModel.onSportSelected(sport) },
                        label = { Text(stringResource(sport.labelRes())) },
                    )
                }
            }
        }
        item {
            PulseCard(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(horizontal = 18.dp, vertical = 6.dp)) {
                    state.records.forEachIndexed { index, record ->
                        if (index > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        RecordRow(record)
                    }
                }
            }
        }
    }
}

@Composable
private fun NewestRecordCard(record: PersonalRecord) {
    PulseCard(
        modifier = Modifier.fillMaxWidth(),
        containerColor = MaterialTheme.colorScheme.primaryContainer,
        contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
    ) {
        Column(modifier = Modifier.padding(22.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(
                stringResource(R.string.records_new).uppercase() + " · " + record.formattedDate(),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.primary,
            )
            Text(
                stringResource(record.kind.labelRes()) + ": " + record.formattedValue(),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.ExtraBold,
            )
        }
    }
}

@Composable
private fun RecordRow(record: PersonalRecord) {
    Row(modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(modifier = Modifier.weight(1f)) {
            Text(stringResource(record.kind.labelRes()), style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Bold)
            Text(record.formattedDate(), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (record.isNew) {
            StatusPill(stringResource(R.string.records_badge_new), modifier = Modifier.padding(end = 10.dp))
        }
        Text(record.formattedValue(), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.ExtraBold)
    }
}

@Composable
private fun PersonalRecord.formattedDate(): String {
    val locale = appLocale()
    return date?.format(DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).withLocale(locale))
        ?: stringResource(R.string.records_not_set_hint)
}

@Composable
private fun PersonalRecord.formattedValue(): String = when {
    seconds != null -> formatClock(seconds!!)
    kind == RecordKind.MostAscent -> stringResource(R.string.records_value_meters, formatNumber(meters ?: 0))
    meters != null -> stringResource(R.string.records_value_km, formatDecimal((meters ?: 0) / 1_000.0))
    count != null -> when (kind) {
        RecordKind.FastestAverageSpeed -> stringResource(R.string.records_value_kmh, count!!)
        RecordKind.HeaviestLift -> stringResource(R.string.records_value_kg, count!!)
        RecordKind.MostRepsSession -> stringResource(R.string.records_value_reps, count!!)
        RecordKind.MostFloorsDay -> stringResource(R.string.records_value_floors, count!!)
        else -> formatNumber(count!!)
    }
    else -> stringResource(R.string.records_no_record)
}

private fun RecordSport.labelRes(): Int = when (this) {
    RecordSport.Running -> R.string.filter_running
    RecordSport.Cycling -> R.string.filter_cycling
    RecordSport.Strength -> R.string.filter_strength
    RecordSport.Walking -> R.string.records_sport_walking
}

private fun RecordKind.labelRes(): Int = when (this) {
    RecordKind.Fastest1K -> R.string.record_fastest_1k
    RecordKind.FastestMile -> R.string.record_fastest_mile
    RecordKind.Fastest5K -> R.string.record_fastest_5k
    RecordKind.Fastest10K -> R.string.record_fastest_10k
    RecordKind.FastestHalf -> R.string.record_fastest_half
    RecordKind.FastestMarathon -> R.string.record_fastest_marathon
    RecordKind.LongestRun -> R.string.record_longest_run
    RecordKind.MostAscent -> R.string.record_most_ascent
    RecordKind.MostStepsDay -> R.string.record_most_steps_day
    RecordKind.MostStepsWeek -> R.string.record_most_steps_week
    RecordKind.MostFloorsDay -> R.string.record_most_floors_day
    RecordKind.LongestRide -> R.string.record_longest_ride
    RecordKind.FastestAverageSpeed -> R.string.record_fastest_speed
    RecordKind.HeaviestLift -> R.string.record_heaviest_lift
    RecordKind.MostRepsSession -> R.string.record_most_reps
}
