package app.pulse.feature.metrics

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import app.pulse.core.designsystem.component.PulseCard
import app.pulse.core.designsystem.component.StatusPill
import app.pulse.core.designsystem.format.appLocale
import app.pulse.core.model.MetricTrend
import app.pulse.core.model.TrendMetric
import java.time.LocalDate
import java.time.format.TextStyle
import kotlin.math.roundToInt

/** True when the metric's week is shown as a spread of readings per day instead of one bar per day. */
internal fun hasRangeWeek(trend: MetricTrend): Boolean = trend.ranges.any { it != null }

/**
 * The week of a metric the watch samples through the day, as the original's week view shows it: for each day a bar from
 * the lowest to the highest reading, a tick at the day's mean and, for heart rate, a dot at the resting rate; above it
 * the week's headline figure and below it the highest, the lowest and the change against the week before.
 */
@Composable
internal fun RangeWeekCard(trend: MetricTrend, title: String, unit: String, color: Color, aboutText: String? = null) {
    val locale = appLocale()
    val today = LocalDate.now()
    val days = (6 downTo 0).map { today.minusDays(it.toLong()) }
    val present = trend.ranges.filterNotNull()
    val isHeartRate = trend.metric == TrendMetric.HeartRate
    val weekMean = present.map { it.average }.average().takeIf { !it.isNaN() }?.roundToInt() ?: 0
    // For heart rate the headline is the resting rate, which the original puts first; the others show the mean reading.
    val headline = if (isHeartRate && trend.average > 0f) trend.average.roundToInt() else weekMean
    val previousMean = trend.previousRanges.filterNotNull().map { it.average }.average().takeIf { !it.isNaN() }
    val change = when {
        isHeartRate -> trend.changeVersusLastWeekPercent
        previousMean != null && previousMean > 0 -> ((weekMean / previousMean - 1) * PERCENT).roundToInt()
        else -> null
    }
    val low = present.minOf { it.low }
    val high = present.maxOf { it.high }
    val axisLow = low - AXIS_MARGIN
    val axisSpan = (high + AXIS_MARGIN - axisLow).coerceAtLeast(1).toFloat()
    val grid = MaterialTheme.colorScheme.outlineVariant
    val dot = MaterialTheme.colorScheme.onSurface
    PulseCard(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.Top) {
                Column {
                    Text(
                        stringResource(if (isHeartRate) R.string.range_resting_average else R.string.trends_week_average),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(headline.toString(), style = MaterialTheme.typography.displaySmall, fontWeight = FontWeight.ExtraBold)
                        Text(unit, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(bottom = 6.dp))
                    }
                }
                StatusPill(title)
            }
            Canvas(Modifier.fillMaxWidth().height(RANGE_HEIGHT)) {
                val slot = size.width / days.size
                val barWidth = slot * 0.34f
                for (line in 0..3) {
                    val y = size.height * line / 3f
                    drawLine(grid, Offset(0f, y), Offset(size.width, y), strokeWidth = 1f)
                }
                fun yOf(value: Float) = size.height * (1f - (value - axisLow) / axisSpan)
                trend.ranges.forEachIndexed { index, range ->
                    if (range == null) return@forEachIndexed
                    val centre = index * slot + slot / 2
                    val top = yOf(range.high.toFloat())
                    val bottom = yOf(range.low.toFloat())
                    drawRoundRect(
                        color = if (index == days.lastIndex) color else color.copy(alpha = 0.55f),
                        topLeft = Offset(centre - barWidth / 2, top),
                        size = Size(barWidth, (bottom - top).coerceAtLeast(barWidth)),
                        cornerRadius = CornerRadius(barWidth / 2),
                    )
                    val meanY = yOf(range.average.toFloat())
                    drawLine(dot, Offset(centre - barWidth / 2 - 3.dp.toPx(), meanY), Offset(centre + barWidth / 2 + 3.dp.toPx(), meanY), strokeWidth = 2.dp.toPx())
                    val resting = trend.values.getOrNull(index)?.takeIf { isHeartRate && it > 0f }
                    if (resting != null) drawCircle(dot, 4.dp.toPx(), Offset(centre, yOf(resting)))
                }
            }
            Row(modifier = Modifier.fillMaxWidth()) {
                days.forEach { date ->
                    Text(
                        date.dayOfWeek.getDisplayName(TextStyle.NARROW, locale),
                        modifier = Modifier.weight(1f),
                        textAlign = TextAlign.Center,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            Text(
                stringResource(if (isHeartRate) R.string.range_legend_heart_rate else R.string.range_legend),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                val highDay = days[trend.ranges.indexOfLast { it?.high == high }.coerceAtLeast(0)].dayOfWeek.getDisplayName(TextStyle.SHORT, locale)
                val lowDay = days[trend.ranges.indexOfLast { it?.low == low }.coerceAtLeast(0)].dayOfWeek.getDisplayName(TextStyle.SHORT, locale)
                RangeTile(high.toString(), stringResource(R.string.range_highest, highDay), Modifier.weight(1f))
                RangeTile(low.toString(), stringResource(R.string.range_lowest, lowDay), Modifier.weight(1f))
                RangeTile(
                    change?.let { stringResource(R.string.trends_percent_change, it) } ?: "–",
                    stringResource(R.string.trends_vs_last_week),
                    Modifier.weight(1f),
                )
            }
            if (aboutText != null) {
                Text(aboutText, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
private fun RangeTile(value: String, label: String, modifier: Modifier = Modifier) {
    Column(modifier = modifier.background(MaterialTheme.colorScheme.surfaceContainer, MaterialTheme.shapes.medium).padding(12.dp)) {
        Text(value, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.ExtraBold)
        Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

private val RANGE_HEIGHT = 150.dp
private const val AXIS_MARGIN = 3
private const val PERCENT = 100
