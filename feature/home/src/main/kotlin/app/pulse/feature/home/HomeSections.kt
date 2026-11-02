package app.pulse.feature.home

import app.pulse.core.designsystem.theme.onAccent
import app.pulse.core.designsystem.theme.accent
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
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
import app.pulse.core.designsystem.format.TintedIcon
import app.pulse.core.designsystem.format.icon
import app.pulse.core.designsystem.format.tint
import app.pulse.core.designsystem.format.labelRes
import app.pulse.core.model.Activity
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.time.format.TextStyle

@Composable
internal fun HeroFigure(label: String, value: String) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, style = MaterialTheme.typography.titleSmall)
    }
}

@Composable
internal fun WeekCard(week: WeekTotals, strip: WeekStrip) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        SectionLabel(stringResource(R.string.home_week_title))
        PulseCard(modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                WeekStripRow(strip)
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
                            TintedIcon(sport.sport.icon, sport.sport.tint, size = 28.dp)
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
                    TintedIcon(activity.sport.icon, activity.sport.tint, size = 36.dp)
                    Column(Modifier.weight(1f)) {
                        Text(activity.name.ifBlank { stringResource(activity.sport.labelRes) }, style = MaterialTheme.typography.titleSmall)
                        Text(
                            activity.startedAt.toLocalDate().format(DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).withLocale(appLocale())) + " · " + formatDuration(activity.durationSeconds.toInt()),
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

/** Monday to Sunday as squares: a day with a workout is filled in the sport's colour, today's letter is bold. */
@Composable
private fun WeekStripRow(strip: WeekStrip) {
    if (strip.size != 7) return
    val today = LocalDate.now().dayOfWeek.value - 1
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        strip.forEachIndexed { index, sport ->
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                if (sport != null) {
                    TintedIcon(sport.icon, sport.tint, size = 34.dp)
                } else {
                    Box(Modifier.size(34.dp).border(1.dp, MaterialTheme.colorScheme.outlineVariant, MaterialTheme.shapes.small))
                }
                Text(
                    DayOfWeek.MONDAY.plus(index.toLong()).getDisplayName(TextStyle.NARROW, appLocale()),
                    style = MaterialTheme.typography.labelSmall,
                    color = if (index == today) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                    fontWeight = if (index == today) androidx.compose.ui.text.font.FontWeight.Bold else null,
                )
            }
        }
    }
}
