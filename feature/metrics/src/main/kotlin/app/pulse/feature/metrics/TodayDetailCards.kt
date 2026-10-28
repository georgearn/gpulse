package app.pulse.feature.metrics

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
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
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import app.pulse.core.designsystem.component.LineChart
import app.pulse.core.designsystem.component.PulseCard
import app.pulse.core.designsystem.format.formatDecimal
import app.pulse.core.designsystem.format.formatNumber
import app.pulse.core.model.DaySample
import app.pulse.core.model.TodayDetail
import app.pulse.core.model.TrendMetric

private const val MINUTES_PER_DAY = 24 * 60

/** True when [metric] has a card for today besides its weekly bars, with something to show in it. */
internal fun hasTodayCard(metric: TrendMetric, today: TodayDetail): Boolean = when (metric) {
    TrendMetric.HeartRate -> today.heartRate.isNotEmpty()
    TrendMetric.Respiration -> today.respiration.isNotEmpty()
    TrendMetric.PulseOx -> today.pulseOx.isNotEmpty()
    TrendMetric.Steps -> today.hourlySteps.any { it > 0 }
    TrendMetric.Calories, TrendMetric.Intensity, TrendMetric.Hydration -> true
    TrendMetric.Vo2Max -> true
    TrendMetric.Weight -> today.weights.isNotEmpty()
    TrendMetric.Stress, TrendMetric.BodyBattery, TrendMetric.Floors, TrendMetric.Distance -> false
}

/** The original's detail screens, one card per metric: the day's curve, steps by hour, the calorie split and so on. */
@Composable
internal fun TodayCard(metric: TrendMetric, today: TodayDetail) {
    when (metric) {
        TrendMetric.HeartRate -> CurveCard(
            title = stringResource(R.string.today_heart_rate),
            unit = stringResource(R.string.trend_unit_bpm),
            samples = today.heartRate,
            color = MaterialTheme.colorScheme.error,
            extra = today.restingHeartRate?.let { stringResource(R.string.today_resting) to it.toString() },
        )
        TrendMetric.Respiration -> CurveCard(
            title = stringResource(R.string.today_respiration),
            unit = stringResource(R.string.trend_unit_breaths),
            samples = today.respiration,
            color = MaterialTheme.colorScheme.tertiary,
        )
        TrendMetric.PulseOx -> CurveCard(
            title = stringResource(R.string.today_pulse_ox),
            unit = "%",
            samples = today.pulseOx,
            color = MaterialTheme.colorScheme.primary,
        )
        TrendMetric.Steps -> HourlyStepsCard(today)
        TrendMetric.Calories -> CaloriesCard(today)
        TrendMetric.Intensity -> IntensityCard(today)
        TrendMetric.Vo2Max -> Vo2Card(today)
        TrendMetric.Weight -> WeightCard(today)
        TrendMetric.Hydration -> HydrationCard(today)
        else -> Unit
    }
}

@Composable
private fun CardTitle(text: String) {
    Text(text, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.ExtraBold, modifier = Modifier.semantics { heading() })
}

@Composable
private fun Figure(label: String, value: String, modifier: Modifier = Modifier) {
    Column(modifier = modifier) {
        Text(value, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.ExtraBold)
        Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/** A day's readings as a line across the 24 hours, with the average, lowest and highest. */
@Composable
private fun CurveCard(title: String, unit: String, samples: List<DaySample>, color: Color, extra: Pair<String, String>? = null) {
    val grid = MaterialTheme.colorScheme.outlineVariant
    PulseCard(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            CardTitle(title)
            val values = samples.map { it.value }
            Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(samples.last().value.toString(), style = MaterialTheme.typography.displaySmall, fontWeight = FontWeight.ExtraBold)
                Text(unit, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(bottom = 6.dp))
            }
            val low = values.min()
            val high = values.max()
            val span = (high - low).coerceAtLeast(1)
            Canvas(Modifier.fillMaxWidth().height(120.dp)) {
                for (quarter in 1..3) {
                    val y = size.height * quarter / 4f
                    drawLine(grid, Offset(0f, y), Offset(size.width, y), strokeWidth = 1f)
                }
                if (samples.size < 2) return@Canvas
                val pad = 6.dp.toPx()
                val path = Path()
                samples.forEachIndexed { index, sample ->
                    val x = size.width * sample.minuteOfDay / MINUTES_PER_DAY
                    val y = pad + (size.height - 2 * pad) * (1f - (sample.value - low) / span.toFloat())
                    if (index == 0) path.moveTo(x, y) else path.lineTo(x, y)
                }
                drawPath(path, color, style = Stroke(2.5.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
            }
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Figure(stringResource(R.string.today_average), values.average().toInt().toString(), Modifier.weight(1f))
                Figure(stringResource(R.string.today_lowest), low.toString(), Modifier.weight(1f))
                Figure(stringResource(R.string.today_highest), high.toString(), Modifier.weight(1f))
                extra?.let { (label, value) -> Figure(label, value, Modifier.weight(1f)) }
            }
        }
    }
}

/** Steps in each hour of today, as the original's steps screen shows them. */
@Composable
private fun HourlyStepsCard(today: TodayDetail) {
    val bar = MaterialTheme.colorScheme.primary
    val empty = MaterialTheme.colorScheme.surfaceVariant
    PulseCard(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            CardTitle(stringResource(R.string.today_steps_by_hour))
            Text(
                stringResource(R.string.today_steps_of_goal, formatNumber(today.steps), formatNumber(today.stepsGoal)),
                style = MaterialTheme.typography.bodyMedium,
            )
            val peak = (today.hourlySteps.maxOrNull() ?: 0).coerceAtLeast(1)
            Canvas(Modifier.fillMaxWidth().height(110.dp)) {
                val slot = size.width / today.hourlySteps.size
                val width = slot * 0.62f
                today.hourlySteps.forEachIndexed { hour, count ->
                    val height = (size.height * count / peak).coerceAtLeast(3.dp.toPx())
                    drawRoundRect(
                        color = if (count > 0) bar else empty,
                        topLeft = Offset(hour * slot + (slot - width) / 2, size.height - height),
                        size = Size(width, height),
                        cornerRadius = CornerRadius(width / 2),
                    )
                }
            }
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                listOf("0", "6", "12", "18", "24").forEach {
                    Text(it, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}

/** Calories split into active (movement) and resting (what the body burns anyway). */
@Composable
private fun CaloriesCard(today: TodayDetail) {
    val total = today.activeCalories + today.restingCalories
    PulseCard(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            CardTitle(stringResource(R.string.today_calories))
            Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(formatNumber(total), style = MaterialTheme.typography.displaySmall, fontWeight = FontWeight.ExtraBold)
                Text(stringResource(R.string.trend_unit_kcal), style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(bottom = 6.dp))
            }
            SplitBar(today.activeCalories, today.restingCalories)
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Figure(stringResource(R.string.today_active), formatNumber(today.activeCalories), Modifier.weight(1f))
                Figure(stringResource(R.string.today_resting), formatNumber(today.restingCalories), Modifier.weight(1f))
                Figure(stringResource(R.string.today_distance), stringResource(R.string.today_km, formatDecimal(today.distanceKm, 1)), Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun SplitBar(first: Int, second: Int) {
    val total = (first + second).coerceAtLeast(1)
    Row(Modifier.fillMaxWidth().height(14.dp).background(MaterialTheme.colorScheme.surfaceVariant, MaterialTheme.shapes.extraSmall)) {
        Box(Modifier.fillMaxHeight().weight((first.coerceAtLeast(0) + 1).toFloat() / (total + 2)).background(MaterialTheme.colorScheme.primary, MaterialTheme.shapes.extraSmall))
        Box(Modifier.fillMaxHeight().weight((second.coerceAtLeast(0) + 1).toFloat() / (total + 2)).background(MaterialTheme.colorScheme.secondary, MaterialTheme.shapes.extraSmall))
    }
}

/** This week's intensity minutes against the weekly target, and today's moderate and vigorous minutes. */
@Composable
private fun IntensityCard(today: TodayDetail) {
    PulseCard(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            CardTitle(stringResource(R.string.today_intensity))
            Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(today.intensityWeek.toString(), style = MaterialTheme.typography.displaySmall, fontWeight = FontWeight.ExtraBold)
                Text(stringResource(R.string.today_intensity_goal, today.intensityGoal), style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(bottom = 6.dp))
            }
            val progress = (today.intensityWeek / today.intensityGoal.coerceAtLeast(1).toFloat()).coerceIn(0f, 1f)
            Box(Modifier.fillMaxWidth().height(14.dp).background(MaterialTheme.colorScheme.surfaceVariant, MaterialTheme.shapes.extraSmall)) {
                Box(Modifier.fillMaxHeight().fillMaxWidth(progress).background(MaterialTheme.colorScheme.primary, MaterialTheme.shapes.extraSmall))
            }
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Figure(stringResource(R.string.today_moderate), today.moderateMinutes.toString(), Modifier.weight(1f))
                Figure(stringResource(R.string.today_vigorous), today.vigorousMinutes.toString(), Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun Vo2Card(today: TodayDetail) {
    PulseCard(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            CardTitle(stringResource(R.string.today_vo2))
            Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(today.vo2Max?.toString() ?: "–", style = MaterialTheme.typography.displaySmall, fontWeight = FontWeight.ExtraBold)
                Text(stringResource(R.string.trend_unit_vo2), style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(bottom = 6.dp))
            }
            Text(
                stringResource(if (today.vo2Max == null) R.string.today_vo2_none else R.string.today_vo2_source),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/** The weights that were logged or imported, as a line with the latest and the change since the first. */
@Composable
private fun WeightCard(today: TodayDetail) {
    val weights = today.weights.sortedBy { it.date }
    PulseCard(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            CardTitle(stringResource(R.string.today_weight))
            Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(formatDecimal(weights.last().kg, 1), style = MaterialTheme.typography.displaySmall, fontWeight = FontWeight.ExtraBold)
                Text(stringResource(R.string.trend_unit_kg), style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(bottom = 6.dp))
            }
            if (weights.size >= 2) LineChart(weights.map { it.kg.toFloat() }, height = 100.dp)
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Figure(stringResource(R.string.today_lowest), formatDecimal(weights.minOf { it.kg }, 1), Modifier.weight(1f))
                Figure(stringResource(R.string.today_highest), formatDecimal(weights.maxOf { it.kg }, 1), Modifier.weight(1f))
                Figure(stringResource(R.string.today_change), formatDecimal(weights.last().kg - weights.first().kg, 1), Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun HydrationCard(today: TodayDetail) {
    PulseCard(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            CardTitle(stringResource(R.string.today_hydration))
            Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(formatNumber(today.hydrationMl), style = MaterialTheme.typography.displaySmall, fontWeight = FontWeight.ExtraBold)
                Text(stringResource(R.string.today_hydration_goal, formatNumber(today.hydrationGoalMl)), style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(bottom = 6.dp))
            }
            val progress = (today.hydrationMl / today.hydrationGoalMl.coerceAtLeast(1).toFloat()).coerceIn(0f, 1f)
            Box(Modifier.fillMaxWidth().height(14.dp).background(MaterialTheme.colorScheme.surfaceVariant, MaterialTheme.shapes.extraSmall)) {
                Box(Modifier.fillMaxHeight().fillMaxWidth(progress).background(MaterialTheme.colorScheme.primary, MaterialTheme.shapes.extraSmall))
            }
        }
    }
}
