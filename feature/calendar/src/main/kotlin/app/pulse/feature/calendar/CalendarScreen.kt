package app.pulse.feature.calendar

import app.pulse.core.designsystem.theme.onAccent
import app.pulse.core.designsystem.theme.accent
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.pulse.core.designsystem.component.PulseCard
import app.pulse.core.designsystem.component.PulseSegmentedTabs
import app.pulse.core.designsystem.component.ScreenHeader
import app.pulse.core.designsystem.component.SectionLabel
import app.pulse.core.designsystem.format.appLocale
import app.pulse.core.designsystem.format.formatDistance
import app.pulse.core.designsystem.format.formatDuration
import app.pulse.core.designsystem.format.formatNumber
import app.pulse.core.designsystem.format.icon
import app.pulse.core.designsystem.format.labelRes
import app.pulse.core.model.DaySummary
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.time.format.TextStyle
import java.time.temporal.WeekFields

@Composable
fun CalendarRoute(onOpenWorkout: (Long) -> Unit, modifier: Modifier = Modifier) {
    val viewModel: CalendarViewModel = hiltViewModel()
    val state by viewModel.state.collectAsStateWithLifecycle()
    Column(
        modifier = modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        ScreenHeader(stringResource(R.string.calendar_title))
        PulseSegmentedTabs(
            options = state.modes.map { stringResource(it.labelRes()) },
            selectedIndex = state.modes.indexOf(state.mode),
            onSelect = { viewModel.onMode(state.modes[it]) },
        )
        MonthHeader(state, viewModel::onMonth)
        MonthGrid(state, viewModel::onSelect)
        DayDetail(state, onOpenWorkout)
    }
}

private fun CalendarMode.labelRes(): Int = when (this) {
    CalendarMode.Steps -> R.string.calendar_mode_steps
    CalendarMode.Workouts -> R.string.calendar_mode_workouts
    CalendarMode.Stress -> R.string.calendar_mode_stress
}

@Composable
private fun MonthHeader(state: CalendarUiState, onMonth: (Long) -> Unit) {
    val title = state.month.month.getDisplayName(TextStyle.FULL_STANDALONE, appLocale()) + " " + state.month.year
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = { onMonth(-1) }) { Icon(Icons.AutoMirrored.Outlined.KeyboardArrowLeft, contentDescription = stringResource(R.string.calendar_previous)) }
        Text(title, style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f), textAlign = TextAlign.Center)
        IconButton(onClick = { onMonth(1) }, enabled = state.canGoNext) { Icon(Icons.AutoMirrored.Outlined.KeyboardArrowRight, contentDescription = stringResource(R.string.calendar_next)) }
    }
}

@Composable
private fun MonthGrid(state: CalendarUiState, onSelect: (LocalDate) -> Unit) {
    val locale = appLocale()
    val first = WeekFields.of(locale).firstDayOfWeek
    val lead = (state.month.atDay(1).dayOfWeek.value - first.value + 7) % 7
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(Modifier.fillMaxWidth()) {
            (0 until 7).forEach { offset ->
                Text(
                    first.plus(offset.toLong()).getDisplayName(TextStyle.NARROW, locale),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f),
                    textAlign = TextAlign.Center,
                )
            }
        }
        val cells: List<LocalDate?> = List(lead) { null } + (1..state.month.lengthOfMonth()).map { state.month.atDay(it) }
        cells.chunked(7).forEach { week ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                week.forEach { date -> Box(Modifier.weight(1f)) { if (date != null) DayCell(date, state, onSelect) } }
                repeat(7 - week.size) { Box(Modifier.weight(1f)) }
            }
        }
    }
}

@Composable
private fun DayCell(date: LocalDate, state: CalendarUiState, onSelect: (LocalDate) -> Unit) {
    val day = state.days[date]
    val sessions = state.workouts[date].orEmpty().size
    val level: Float = when (state.mode) {
        CalendarMode.Steps -> if (day?.steps != null && (day.stepGoal ?: 0) > 0) day.steps!!.toFloat() / day.stepGoal!! else 0f
        CalendarMode.Workouts -> (sessions / 2f)
        CalendarMode.Stress -> day?.stressAverage?.let { it / 100f } ?: 0f
    }.coerceIn(0f, 1f)
    val future = date.isAfter(LocalDate.now())
    val selected = date == state.selected
    val fill = MaterialTheme.accent.copy(alpha = if (future) 0f else 0.15f + 0.65f * level)
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .aspectRatio(1f)
            .clip(MaterialTheme.shapes.small)
            .background(if (level > 0f) fill else MaterialTheme.colorScheme.surfaceContainerLowest)
            .border(if (selected) 2.dp else 1.dp, if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant, MaterialTheme.shapes.small)
            .clickable(enabled = !future) { onSelect(date) }
            .semantics { contentDescription = date.toString() },
        contentAlignment = Alignment.Center,
    ) {
        val ink = if (future) MaterialTheme.colorScheme.outline else if (level > 0.6f) MaterialTheme.onAccent else MaterialTheme.colorScheme.onSurface
        Text(date.dayOfMonth.toString(), style = MaterialTheme.typography.labelLarge, color = ink)
        // One block per workout of the day, up to three, so a day with training can be found at a glance in any mode.
        if (sessions > 0) {
            Row(
                modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                repeat(sessions.coerceAtMost(3)) { Box(Modifier.size(width = 6.dp, height = 3.dp).background(MaterialTheme.colorScheme.primary)) }
            }
        }
    }
}

@Composable
private fun DayDetail(state: CalendarUiState, onOpenWorkout: (Long) -> Unit) {
    val date = state.selected
    val day = state.days[date]
    val workouts = state.workouts[date].orEmpty()
    SectionLabel(date.format(DateTimeFormatter.ofLocalizedDate(FormatStyle.FULL).withLocale(appLocale())))
    PulseCard(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            if (day == null) {
                Text(stringResource(R.string.calendar_no_totals), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            } else {
                DayFigures(day)
            }
        }
    }
    SectionLabel(stringResource(R.string.calendar_workouts))
    if (workouts.isEmpty()) {
        Text(stringResource(R.string.calendar_no_workouts), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
    workouts.forEach { activity ->
        PulseCard(Modifier.fillMaxWidth(), onClick = { onOpenWorkout(activity.id) }) {
            Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                Icon(activity.sport.icon, contentDescription = null)
                Column(Modifier.weight(1f)) {
                    Text(activity.name.ifBlank { stringResource(activity.sport.labelRes) }, style = MaterialTheme.typography.titleSmall)
                    Text(formatDuration(activity.durationSeconds.toInt()), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                activity.distanceMeters?.let { Text(formatDistance(it), style = MaterialTheme.typography.titleSmall) }
            }
        }
    }
}

@Composable
private fun DayFigures(day: DaySummary) {
    day.steps?.let { steps ->
        Text(stringResource(R.string.calendar_day_steps, formatNumber(steps)), style = MaterialTheme.typography.titleLarge)
        day.stepGoal?.takeIf { it > 0 }?.let { goal ->
            Text(stringResource(R.string.calendar_day_goal, steps * 100 / goal), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
    FigureLine(stringResource(R.string.calendar_day_distance), day.distanceMeters?.let { formatDistance(it) })
    FigureLine(stringResource(R.string.calendar_day_floors), day.floorsUp?.toString())
    FigureLine(stringResource(R.string.calendar_day_calories), day.caloriesTotal?.let { formatNumber(it) })
    FigureLine(stringResource(R.string.calendar_day_resting), day.restingHeartRate?.let { "$it bpm" })
    FigureLine(stringResource(R.string.calendar_day_stress), day.stressAverage?.toString())
}

@Composable
private fun FigureLine(label: String, value: String?) {
    if (value == null) return
    Row(Modifier.fillMaxWidth().padding(top = 4.dp), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, style = MaterialTheme.typography.titleSmall)
    }
}
