package app.pulse.feature.home

import app.pulse.core.designsystem.theme.onAccent
import app.pulse.core.designsystem.theme.accent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import app.pulse.core.designsystem.component.BarChart
import app.pulse.core.designsystem.component.PulseCard
import app.pulse.core.designsystem.component.ProgressRing
import app.pulse.core.designsystem.component.SectionLabel
import app.pulse.core.designsystem.format.appLocale
import app.pulse.core.designsystem.format.formatDistance
import app.pulse.core.designsystem.format.formatDuration
import app.pulse.core.designsystem.format.formatNumber
import app.pulse.core.designsystem.format.icon
import app.pulse.core.designsystem.format.labelRes
import app.pulse.core.model.Activity
import java.time.LocalDate
import java.time.format.TextStyle

@Composable
internal fun ActivityHero(state: HomeUiState, onClick: () -> Unit) {
    val today = state.today
    val steps = today?.steps
    val goal = today?.stepGoal
    PulseCard(modifier = Modifier.fillMaxWidth(), onClick = onClick) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(20.dp), verticalAlignment = Alignment.CenterVertically) {
                ProgressRing(
                    progress = if (steps != null && goal != null && goal > 0) steps.toFloat() / goal else 0f,
                    size = 112.dp,
                    strokeWidth = 10.dp,
                    color = MaterialTheme.accent,
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(steps?.let(::formatNumber) ?: "–", style = MaterialTheme.typography.headlineMedium)
                        Text(stringResource(R.string.home_steps), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.weight(1f)) {
                    if (goal != null) Text(stringResource(R.string.home_steps_goal, formatNumber(goal)), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    today?.distanceMeters?.let { HeroFigure(stringResource(R.string.home_distance), formatDistance(it)) }
                    today?.floorsUp?.let { HeroFigure(stringResource(R.string.home_floors), it.toString()) }
                    today?.caloriesActive?.let { HeroFigure(stringResource(R.string.home_active_calories), formatNumber(it)) }
                }
            }
            if (state.intensityWeek != null && state.intensityGoal != null && state.intensityGoal > 0) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(stringResource(R.string.home_intensity_week), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(stringResource(R.string.home_intensity_value, state.intensityWeek, state.intensityGoal), style = MaterialTheme.typography.labelMedium)
                    }
                    LinearProgressIndicator(progress = { (state.intensityWeek.toFloat() / state.intensityGoal).coerceIn(0f, 1f) }, modifier = Modifier.fillMaxWidth(), strokeCap = StrokeCap.Butt, gapSize = 0.dp, drawStopIndicator = {})
                }
            }
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(stringResource(R.string.home_last_seven_days), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                BarChart(values = state.lastSeven.map { it?.steps?.toFloat() }, goal = goal?.toFloat(), height = 96.dp)
                Row(Modifier.fillMaxWidth()) {
                    val today = LocalDate.now()
                    (6 downTo 0).forEach { back ->
                        Text(
                            today.minusDays(back.toLong()).dayOfWeek.getDisplayName(TextStyle.NARROW, appLocale()),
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

@Composable
private fun HeroFigure(label: String, value: String) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, style = MaterialTheme.typography.titleSmall)
    }
}

@Composable
internal fun WeekCard(week: WeekTotals) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        SectionLabel(stringResource(R.string.home_week_title))
        PulseCard(modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                if (week.sessions == 0) {
                    Text(stringResource(R.string.home_no_workouts), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                } else {
                    Row(horizontalArrangement = Arrangement.spacedBy(24.dp)) {
                        Text(stringResource(R.string.home_week_sessions, week.sessions), style = MaterialTheme.typography.titleLarge)
                        Text(formatDuration(week.seconds), style = MaterialTheme.typography.titleLarge)
                        if (week.meters > 0) Text(formatDistance(week.meters), style = MaterialTheme.typography.titleLarge)
                    }
                    week.bySport.forEach { sport ->
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            androidx.compose.material3.Icon(sport.sport.icon, contentDescription = null, modifier = Modifier.padding(end = 2.dp))
                            Text(stringResource(sport.sport.labelRes), style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                            Text(formatDuration(sport.seconds), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun RecentWorkouts(recent: List<Activity>, onOpen: (Long) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        SectionLabel(stringResource(R.string.home_recent_title))
        recent.forEach { activity ->
            PulseCard(modifier = Modifier.fillMaxWidth(), onClick = { onOpen(activity.id) }) {
                Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    androidx.compose.material3.Icon(activity.sport.icon, contentDescription = null)
                    Column(Modifier.weight(1f)) {
                        Text(activity.name.ifBlank { stringResource(activity.sport.labelRes) }, style = MaterialTheme.typography.titleSmall)
                        Text(
                            activity.startedAt.toLocalDate().toString() + " · " + formatDuration(activity.durationSeconds.toInt()),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    activity.distanceMeters?.let { Text(formatDistance(it), style = MaterialTheme.typography.titleSmall) }
                }
            }
        }
    }
}
