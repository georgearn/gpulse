package app.pulse.feature.calendar

import app.pulse.core.designsystem.format.appLocale
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import app.pulse.core.designsystem.component.PulseCard
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.format.TextStyle

@Composable
internal fun MonthCard(state: CalendarUiState, actions: CalendarActions) {
    val locale = appLocale()
    val leading = state.month.atDay(1).dayOfWeek.value - 1
    val cells: List<LocalDate?> = List(leading) { null } + (1..state.month.lengthOfMonth()).map { state.month.atDay(it) }
    PulseCard(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    state.month.month.getDisplayName(TextStyle.FULL_STANDALONE, locale) + " " + state.month.year,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.ExtraBold,
                    modifier = Modifier.weight(1f),
                )
                IconButton(onClick = actions::onPreviousMonth) {
                    Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, stringResource(R.string.calendar_previous_month))
                }
                IconButton(onClick = actions::onNextMonth, enabled = state.canGoNext) {
                    Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, stringResource(R.string.calendar_next_month))
                }
            }
            Row(modifier = Modifier.fillMaxWidth()) {
                DayOfWeek.entries.forEach { day ->
                    Text(
                        day.getDisplayName(TextStyle.NARROW, locale),
                        modifier = Modifier.weight(1f),
                        textAlign = TextAlign.Center,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            cells.chunked(7).forEach { week ->
                Row(modifier = Modifier.fillMaxWidth()) {
                    week.forEach { date -> DayCell(date, state, actions, Modifier.weight(1f)) }
                    repeat(7 - week.size) { Box(Modifier.weight(1f)) }
                }
            }
            Legend()
        }
    }
}

@Composable
private fun DayCell(date: LocalDate?, state: CalendarUiState, actions: CalendarActions, modifier: Modifier) {
    Box(modifier = modifier.size(44.dp), contentAlignment = Alignment.Center) {
        if (date == null) return@Box
        val record = state.days[date]
        val progress = record?.progress(state.mode)
        val scheme = MaterialTheme.colorScheme
        val (background, content) = when {
            progress == null -> Color.Transparent to scheme.outline
            progress >= 1f -> scheme.primary to scheme.onPrimary
            progress >= 0.7f -> scheme.primaryContainer to scheme.onPrimaryContainer
            else -> scheme.surfaceContainerHigh to scheme.onSurface
        }
        val selected = date == state.selectedDate
        Box(
            modifier = Modifier
                .size(36.dp)
                .clip(CircleShape)
                .background(background)
                .then(if (selected) Modifier.border(2.dp, scheme.onSurface, CircleShape) else Modifier)
                .clickable(enabled = record != null) { actions.onDaySelected(date) },
            contentAlignment = Alignment.Center,
        ) {
            Text(date.dayOfMonth.toString(), color = content, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
        }
        if (record?.workoutIds?.isNotEmpty() == true) {
            Box(Modifier.align(Alignment.BottomCenter).size(5.dp).background(scheme.error, CircleShape))
        }
    }
}

@Composable
private fun Legend() {
    val scheme = MaterialTheme.colorScheme
    Row(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
        LegendItem(scheme.primary, stringResource(R.string.calendar_legend_goal), 12)
        LegendItem(scheme.primaryContainer, stringResource(R.string.calendar_legend_partial), 12)
        LegendItem(scheme.error, stringResource(R.string.calendar_legend_workout), 5)
    }
}

@Composable
private fun LegendItem(color: Color, label: String, dot: Int) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Box(Modifier.size(dot.dp).background(color, CircleShape))
        Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
