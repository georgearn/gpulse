package app.pulse.feature.metrics

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import app.pulse.core.designsystem.component.LineChart
import app.pulse.core.designsystem.component.PulseCard
import app.pulse.core.designsystem.format.appLocale
import app.pulse.core.model.HeartRateHistory
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import kotlin.math.roundToInt

private val RangesInDays = listOf(30, 90, 365)
private const val RECENT_WORKOUTS = 6
private const val AXIS_MARGIN = 4

/**
 * Heart rate over the past, which the original's heart rate screen shows beside the day: the resting rate day by day
 * with its lowest, highest and average, and the rate in each workout with the peaks and the recent ones listed.
 */
@Composable
internal fun HeartRateHistoryCards(history: HeartRateHistory) {
    var rangeIndex by rememberSaveable { mutableIntStateOf(0) }
    val since = LocalDate.now().minusDays(RangesInDays[rangeIndex].toLong())
    val resting = history.resting.filter { !it.date.isBefore(since) }
    val workouts = history.workouts.filter { !it.startedAt.toLocalDate().isBefore(since) }
    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(R.string.history_30_days, R.string.history_90_days, R.string.history_year).forEachIndexed { index, label ->
                FilterChip(selected = index == rangeIndex, onClick = { rangeIndex = index }, label = { Text(stringResource(label)) })
            }
        }
        RestingHistoryCard(resting)
        WorkoutHeartRateCard(workouts)
    }
}

@Composable
private fun HistoryTitle(text: String) {
    Text(text, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.ExtraBold)
}

@Composable
private fun HistoryFigure(label: String, value: String, modifier: Modifier = Modifier) {
    Column(modifier = modifier) {
        Text(value, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.ExtraBold)
        Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun RestingHistoryCard(resting: List<app.pulse.core.model.RestingPoint>) {
    val shortDate = DateTimeFormatter.ofPattern("d MMM", appLocale())
    PulseCard(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            HistoryTitle(stringResource(R.string.history_resting_title))
            if (resting.isEmpty()) {
                Text(stringResource(R.string.history_none), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                return@Column
            }
            val latest = resting.last()
            Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(latest.bpm.toString(), style = MaterialTheme.typography.displaySmall, fontWeight = FontWeight.ExtraBold)
                Text(stringResource(R.string.history_latest, latest.date.format(shortDate)), style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(bottom = 6.dp))
            }
            if (resting.size >= 2) LineChart(resting.map { it.bpm.toFloat() }, color = MaterialTheme.colorScheme.error, height = 120.dp)
            val lowest = resting.minBy { it.bpm }
            val highest = resting.maxBy { it.bpm }
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                HistoryFigure(stringResource(R.string.history_lowest, lowest.date.format(shortDate)), lowest.bpm.toString(), Modifier.weight(1f))
                HistoryFigure(stringResource(R.string.history_highest, highest.date.format(shortDate)), highest.bpm.toString(), Modifier.weight(1f))
                HistoryFigure(stringResource(R.string.today_average), resting.map { it.bpm }.average().roundToInt().toString(), Modifier.weight(1f))
            }
            if (resting.size >= 2) {
                val change = resting.last().bpm - resting.first().bpm
                Text(
                    stringResource(R.string.history_change, if (change > 0) "+$change" else change.toString(), resting.size),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun WorkoutHeartRateCard(workouts: List<app.pulse.core.model.WorkoutHeartRate>) {
    val shortDate = DateTimeFormatter.ofPattern("d MMM", appLocale())
    val grid = MaterialTheme.colorScheme.outlineVariant
    val average = MaterialTheme.colorScheme.primary
    val peak = MaterialTheme.colorScheme.error
    PulseCard(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            HistoryTitle(stringResource(R.string.history_workouts_title))
            if (workouts.isEmpty()) {
                Text(stringResource(R.string.history_none), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                return@Column
            }
            val highestPeak = workouts.maxBy { it.maxBpm }
            val highestAverage = workouts.maxBy { it.averageBpm }
            val axisLow = (workouts.minOf { it.averageBpm } - AXIS_MARGIN).coerceAtLeast(0)
            val axisSpan = (highestPeak.maxBpm + AXIS_MARGIN - axisLow).coerceAtLeast(1).toFloat()
            Canvas(Modifier.fillMaxWidth().height(140.dp)) {
                for (line in 0..3) {
                    val y = size.height * line / 3f
                    drawLine(grid, Offset(0f, y), Offset(size.width, y), strokeWidth = 1f)
                }
                val slot = size.width / workouts.size
                val barWidth = (slot * 0.5f).coerceIn(3.dp.toPx(), 14.dp.toPx())
                fun yOf(value: Int) = size.height * (1f - (value - axisLow) / axisSpan)
                workouts.forEachIndexed { index, workout ->
                    val centre = index * slot + slot / 2
                    // The bar runs from the workout's average up to its peak.
                    val top = yOf(workout.maxBpm)
                    val bottom = yOf(workout.averageBpm)
                    drawRoundRect(peak.copy(alpha = 0.55f), Offset(centre - barWidth / 2, top), Size(barWidth, (bottom - top).coerceAtLeast(barWidth)), CornerRadius(barWidth / 2))
                    drawCircle(average, barWidth / 2, Offset(centre, bottom))
                }
            }
            Text(stringResource(R.string.history_workouts_legend), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                HistoryFigure(stringResource(R.string.history_peak, highestPeak.startedAt.format(shortDate)), highestPeak.maxBpm.toString(), Modifier.weight(1f))
                HistoryFigure(stringResource(R.string.history_highest_average, highestAverage.startedAt.format(shortDate)), highestAverage.averageBpm.toString(), Modifier.weight(1f))
                HistoryFigure(stringResource(R.string.history_workout_count), workouts.size.toString(), Modifier.weight(1f))
            }
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                HistoryFigure(stringResource(R.string.history_average_of_averages), workouts.map { it.averageBpm }.average().roundToInt().toString(), Modifier.weight(1f))
                HistoryFigure(stringResource(R.string.history_average_peak), workouts.map { it.maxBpm }.average().roundToInt().toString(), Modifier.weight(1f))
                HistoryFigure(stringResource(R.string.history_total_minutes), workouts.sumOf { it.minutes }.toString(), Modifier.weight(1f))
            }
            workouts.takeLast(RECENT_WORKOUTS).reversed().forEach { workout ->
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Column(Modifier.weight(1f)) {
                        Text(workout.title.ifBlank { stringResource(R.string.history_workout) }, style = MaterialTheme.typography.bodyMedium, maxLines = 1)
                        Text(
                            "${workout.startedAt.format(shortDate)} · ${stringResource(R.string.history_minutes, workout.minutes)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Text(
                        stringResource(R.string.history_average_peak_pair, workout.averageBpm, workout.maxBpm),
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.ExtraBold,
                    )
                }
            }
        }
    }
}
