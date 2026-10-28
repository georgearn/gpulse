package app.pulse.feature.training

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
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
import app.pulse.core.designsystem.component.SectionLabel
import app.pulse.core.designsystem.format.formatClock
import app.pulse.core.designsystem.format.displayName
import app.pulse.core.designsystem.format.displayTitle
import app.pulse.core.designsystem.format.formatDistanceKm
import app.pulse.core.designsystem.format.icon
import app.pulse.core.model.Workout
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.util.Locale

private val MONTH_FORMAT = DateTimeFormatter.ofPattern("MMMM yyyy", Locale.ENGLISH)
private val DAY_FORMAT = DateTimeFormatter.ofPattern("MMM d", Locale.ENGLISH)

@Composable
internal fun WorkoutsTab(
    onOpenWorkout: ((String) -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val viewModel: TrainingViewModel = hiltViewModel()
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    TrainingContent(uiState, viewModel::onFilterSelected, onOpenWorkout, modifier)
}

@Composable
internal fun TrainingContent(
    state: TrainingUiState,
    onFilterSelected: (WorkoutFilter) -> Unit,
    onOpenWorkout: ((String) -> Unit)?,
    modifier: Modifier = Modifier,
) {
    when (state) {
        TrainingUiState.Loading -> Box(modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            CircularProgressIndicator()
        }
        TrainingUiState.Error -> Box(modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text(stringResource(R.string.training_error))
        }
        is TrainingUiState.Content -> LazyColumn(
            modifier = modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            item { WeekSummaryCard(state.week) }
            item { FilterRow(state.filter, onFilterSelected) }
            // Newest first: the last seven days under their own heading, everything older grouped by month.
            val today = LocalDate.now()
            state.workouts.groupBy { workout ->
                val date = workout.startedAt.toLocalDate()
                if (!date.isBefore(today.minusDays(6))) null else YearMonth.from(date)
            }.forEach { (month, workouts) ->
                item(key = "header-${month ?: "recent"}") {
                    SectionLabel(month?.format(MONTH_FORMAT) ?: stringResource(R.string.training_this_week))
                }
                items(workouts, key = { it.id }) { workout ->
                    WorkoutRow(workout, onClick = onOpenWorkout?.let { open -> { open(workout.id) } })
                }
            }
        }
    }
}

@Composable
private fun FilterRow(selected: WorkoutFilter, onSelect: (WorkoutFilter) -> Unit) {
    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        items(WorkoutFilter.entries) { filter ->
            FilterChip(
                selected = filter == selected,
                onClick = { onSelect(filter) },
                label = {
                    Text(
                        stringResource(
                            when (filter) {
                                WorkoutFilter.All -> R.string.filter_all
                                WorkoutFilter.Running -> R.string.filter_running
                                WorkoutFilter.Strength -> R.string.filter_strength
                                WorkoutFilter.Cycling -> R.string.filter_cycling
                            },
                        ),
                    )
                },
            )
        }
    }
}

@Composable
private fun WorkoutRow(workout: Workout, onClick: (() -> Unit)?) {
    PulseCard(modifier = Modifier.fillMaxWidth(), onClick = onClick) {
        Row(
            modifier = Modifier.padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Box(
                Modifier.size(46.dp).background(MaterialTheme.colorScheme.primaryContainer, MaterialTheme.shapes.medium),
                contentAlignment = Alignment.Center,
            ) {
                Icon(workout.type.icon, contentDescription = null, tint = MaterialTheme.colorScheme.onPrimaryContainer)
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(workout.displayTitle(), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.ExtraBold)
                val duration = formatClock(workout.durationSeconds)
                val meta = workout.distanceMeters?.let { meters ->
                    stringResource(R.string.workout_meta_duration_distance, workout.type.displayName(), duration, formatDistanceKm(meters))
                } ?: stringResource(R.string.workout_meta_duration, workout.type.displayName(), duration)
                Text(
                    workout.startedAt.format(DAY_FORMAT) + " · " + meta,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Column(horizontalAlignment = Alignment.End) {
                Text(
                    workout.aerobicEffect.toString(),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.ExtraBold,
                    color = MaterialTheme.colorScheme.primary,
                )
                Text(workout.effect.displayName(), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}
