package app.pulse.feature.training

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.pulse.core.designsystem.component.BarChart
import app.pulse.core.designsystem.component.PulseCard
import app.pulse.core.designsystem.component.PulseSegmentedTabs
import app.pulse.core.designsystem.component.ScreenHeader
import app.pulse.core.designsystem.component.SectionLabel
import app.pulse.core.designsystem.format.appLocale
import app.pulse.core.designsystem.format.formatDistance
import app.pulse.core.designsystem.format.formatDuration
import app.pulse.core.designsystem.format.formatPaceWithUnit
import app.pulse.core.designsystem.format.icon
import app.pulse.core.designsystem.format.labelRes
import app.pulse.core.model.Activity
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.time.format.TextStyle

@Composable
fun TrainingRoute(onOpenWorkout: (Long) -> Unit, modifier: Modifier = Modifier) {
    val viewModel: TrainingViewModel = hiltViewModel()
    val state by viewModel.state.collectAsStateWithLifecycle()
    var tab by rememberSaveable { mutableIntStateOf(0) }
    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item { ScreenHeader(stringResource(R.string.training_title)) }
        item {
            PulseSegmentedTabs(
                options = listOf(stringResource(R.string.training_tab_workouts), stringResource(R.string.training_tab_records)),
                selectedIndex = tab,
                onSelect = { tab = it },
            )
        }
        if (state.sports.isEmpty()) {
            item { Text(stringResource(R.string.training_no_sports), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant) }
        } else if (tab == 0) {
            workoutsTab(state, viewModel::onFilter, onOpenWorkout)
        } else {
            recordsTab(state, onOpenWorkout)
        }
    }
}

private fun androidx.compose.foundation.lazy.LazyListScope.workoutsTab(
    state: TrainingUiState,
    onFilter: (app.pulse.core.model.SportGroup?) -> Unit,
    onOpen: (Long) -> Unit,
) {
    item {
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(selected = state.filter == null, onClick = { onFilter(null) }, label = { Text(stringResource(R.string.training_filter_all)) })
            state.sports.forEach { sport ->
                FilterChip(selected = state.filter == sport, onClick = { onFilter(sport) }, label = { Text(stringResource(sport.labelRes)) })
            }
        }
    }
    if (state.workouts.isEmpty()) {
        item { EmptyWorkouts() }
        return
    }
    item {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            SectionLabel(stringResource(R.string.training_weeks_title))
            PulseCard(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    BarChart(values = state.weeks.map { it.seconds.toFloat() }, height = 96.dp)
                    Row(Modifier.fillMaxWidth()) {
                        state.weeks.forEach { week ->
                            Text(
                                week.weekStart.dayOfMonth.toString(),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.weight(1f),
                                textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                            )
                        }
                    }
                }
            }
        }
    }
    items(state.workouts, key = { it.id }) { activity -> WorkoutCard(activity, onClick = { onOpen(activity.id) }) }
}

@Composable
private fun EmptyWorkouts() {
    PulseCard(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(stringResource(R.string.training_none_title), style = MaterialTheme.typography.titleMedium)
            Text(stringResource(R.string.training_none_body), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
internal fun WorkoutCard(activity: Activity, onClick: () -> Unit) {
    val date = activity.startedAt.format(DateTimeFormatter.ofLocalizedDateTime(FormatStyle.MEDIUM, FormatStyle.SHORT).withLocale(appLocale()))
    PulseCard(Modifier.fillMaxWidth(), onClick = onClick) {
        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            Icon(activity.sport.icon, contentDescription = null)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(activity.name.ifBlank { stringResource(activity.sport.labelRes) }, style = MaterialTheme.typography.titleSmall)
                Text(date, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Column(horizontalAlignment = Alignment.End) {
                activity.distanceMeters?.let { Text(formatDistance(it), style = MaterialTheme.typography.titleSmall) }
                Text(formatDuration(activity.durationSeconds.toInt()), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

private fun androidx.compose.foundation.lazy.LazyListScope.recordsTab(state: TrainingUiState, onOpen: (Long) -> Unit) {
    if (state.records.isEmpty()) {
        item { Text(stringResource(R.string.records_none), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant) }
        return
    }
    items(state.records, key = { it.kind }) { record -> RecordCard(record, onOpen) }
}

@Composable
private fun RecordCard(record: RecordEntry, onOpen: (Long) -> Unit) {
    val label = when (record.kind) {
        RecordKind.Fastest1k -> R.string.record_fastest_1k
        RecordKind.FastestMile -> R.string.record_fastest_mile
        RecordKind.Fastest5k -> R.string.record_fastest_5k
        RecordKind.LongestDistance -> R.string.record_longest_distance
        RecordKind.LongestTime -> R.string.record_longest_time
        RecordKind.HighestLoad -> R.string.record_highest_load
        RecordKind.MostCalories -> R.string.record_most_calories
        RecordKind.BestStepsDay -> R.string.record_best_steps_day
    }
    val value = when (record.kind) {
        RecordKind.Fastest1k, RecordKind.FastestMile, RecordKind.Fastest5k, RecordKind.LongestTime ->
            if (record.kind == RecordKind.LongestTime) formatDuration(record.value.toInt()) else app.pulse.core.designsystem.format.formatClock(record.value.toInt())
        RecordKind.LongestDistance -> formatDistance(record.value)
        else -> app.pulse.core.designsystem.format.formatNumber(record.value.toInt())
    }
    val date = (record.activity?.startedAt?.toLocalDate() ?: record.date)?.format(DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).withLocale(appLocale()))
    PulseCard(Modifier.fillMaxWidth(), onClick = record.activity?.let { activity -> { onOpen(activity.id) } }) {
        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(stringResource(label), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(value, style = MaterialTheme.typography.headlineSmall)
            }
            Column(horizontalAlignment = Alignment.End) {
                record.activity?.let { Text(stringResource(it.sport.labelRes), style = MaterialTheme.typography.bodySmall) }
                date?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
            }
        }
    }
}
