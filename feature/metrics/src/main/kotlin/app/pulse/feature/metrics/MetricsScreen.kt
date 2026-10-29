package app.pulse.feature.metrics

import app.pulse.core.designsystem.format.appLocale
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import app.pulse.core.designsystem.format.formatDecimal
import app.pulse.core.designsystem.format.formatNumber
import app.pulse.core.model.MetricTrend
import app.pulse.core.model.TrendMetric
import java.time.LocalDate
import java.time.format.TextStyle

private val BarAreaHeight = 108.dp

@Composable
fun MetricsRoute(onBack: () -> Unit, modifier: Modifier = Modifier) {
    val viewModel: MetricsViewModel = hiltViewModel()
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.trends_back))
                }
                Text(stringResource(R.string.trends_title), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.ExtraBold)
            }
        }
        item {
            // The row follows the selection, so a metric opened from a Home tile is in view and the chip tapped stays in view.
            val chips = rememberLazyListState()
            LaunchedEffect(state.selected) {
                chips.animateScrollToItem(maxOf(0, TrendMetric.entries.indexOf(state.selected) - 1))
            }
            LazyRow(state = chips, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(TrendMetric.entries) { metric ->
                    FilterChip(
                        selected = metric == state.selected,
                        onClick = { viewModel.onMetricSelected(metric) },
                        label = { Text(stringResource(metric.labelRes())) },
                    )
                }
            }
        }
        if (state.selected == TrendMetric.Stress) {
            state.stressDay?.takeIf { it.samples.isNotEmpty() }?.let { day -> item { StressDayCard(day) } }
        }
        if (state.selected == TrendMetric.BodyBattery) {
            state.batteryDay?.takeIf { it.samples.isNotEmpty() }?.let { day -> item { BodyBatteryDayCard(day) } }
        }
        state.today?.takeIf { hasTodayCard(state.selected, it) }?.let { today -> item { TodayCard(state.selected, today) } }
        state.trend?.takeIf { it.metric.weekly }?.let { trend ->
            item {
                if (hasRangeWeek(trend)) {
                    RangeWeekCard(
                        trend = trend,
                        title = stringResource(trend.metric.labelRes()),
                        unit = stringResource(trend.metric.unitRes()),
                        color = when (trend.metric) {
                            TrendMetric.HeartRate -> MaterialTheme.colorScheme.error
                            TrendMetric.Respiration -> MaterialTheme.colorScheme.tertiary
                            TrendMetric.Stress -> MaterialTheme.colorScheme.secondary
                            else -> MaterialTheme.colorScheme.primary
                        },
                        aboutText = stringResource(
                            when (trend.metric) {
                                TrendMetric.HeartRate -> R.string.range_about_heart_rate
                                TrendMetric.Respiration -> R.string.range_about_respiration
                                TrendMetric.Stress -> R.string.range_about_stress
                                else -> R.string.range_about_pulse_ox
                            },
                        ),
                    )
                } else {
                    TrendCard(trend)
                }
            }
        }
    }
}

@Composable
private fun TrendCard(trend: MetricTrend) {
    val locale = appLocale()
    val today = LocalDate.now()
    val days = (6 downTo 0).map { today.minusDays(it.toLong()) }
    val goal = trend.metric.goal
    val maxValue = maxOf(trend.values.max(), goal ?: 0f, 1f)
    PulseCard(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.Top) {
                Column {
                    Text(stringResource(R.string.trends_week_average), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(barLabel(trend.metric, trend.average), style = MaterialTheme.typography.displaySmall, fontWeight = FontWeight.ExtraBold)
                        Text(stringResource(trend.metric.unitRes()), style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(bottom = 6.dp))
                    }
                }
                StatusPill(stringResource(R.string.trends_from_watch))
            }
            Row(
                modifier = Modifier.fillMaxWidth().height(BarAreaHeight + 44.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Bottom,
            ) {
                trend.values.forEachIndexed { index, value ->
                    val reached = goal != null && value >= goal
                    val color = when {
                        index == trend.values.lastIndex -> MaterialTheme.colorScheme.primary
                        reached -> MaterialTheme.colorScheme.tertiary
                        else -> MaterialTheme.colorScheme.primaryContainer
                    }
                    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        // The reading on top of each bar, so the week can be read without a legend.
                        Text(
                            if (value > 0f) barLabel(trend.metric, value) else "",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Box(Modifier.width(24.dp).height(BarAreaHeight * (value / maxValue)).background(color, MaterialTheme.shapes.extraSmall))
                        Text(days[index].dayOfWeek.getDisplayName(TextStyle.NARROW, locale), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
            if (goal != null) {
                Text(stringResource(R.string.trends_goal, formatNumber(goal.toInt())), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                val bestDay = days[trend.bestIndex].dayOfWeek.getDisplayName(TextStyle.SHORT, locale)
                SummaryTile(formatNumber(trend.values[trend.bestIndex].toInt()), stringResource(trend.metric.bestLabelRes(), bestDay), Modifier.weight(1f))
                if (goal != null) {
                    SummaryTile(stringResource(R.string.trends_goal_days, trend.goalReachedDays), stringResource(R.string.trends_goal_reached), Modifier.weight(1f))
                }
                SummaryTile(
                    stringResource(R.string.trends_percent_change, trend.changeVersusLastWeekPercent),
                    stringResource(R.string.trends_vs_last_week),
                    Modifier.weight(1f),
                )
            }
            if (trend.metric in CUMULATIVE_METRICS) {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    SummaryTile(barLabel(trend.metric, trend.values.sum()), stringResource(R.string.trends_total), Modifier.weight(1f))
                    SummaryTile(barLabel(trend.metric, trend.average), stringResource(R.string.trends_daily_average), Modifier.weight(1f))
                }
            }
        }
    }
}

private val CUMULATIVE_METRICS = setOf(
    TrendMetric.Steps, TrendMetric.Floors, TrendMetric.Distance, TrendMetric.Calories, TrendMetric.Intensity, TrendMetric.Hydration,
)

/** A weekly figure as the card shows it: kilometres and kilograms keep a decimal, the rest are whole numbers. */
private fun barLabel(metric: TrendMetric, value: Float): String =
    if (metric == TrendMetric.Distance || metric == TrendMetric.Weight) formatDecimal(value.toDouble(), 1) else formatNumber(value.toInt())

@Composable
private fun SummaryTile(value: String, label: String, modifier: Modifier = Modifier) {
    Column(modifier = modifier.background(MaterialTheme.colorScheme.surfaceContainer, MaterialTheme.shapes.medium).padding(12.dp)) {
        Text(value, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.ExtraBold)
        Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

private fun TrendMetric.labelRes(): Int = when (this) {
    TrendMetric.Steps -> R.string.trend_steps
    TrendMetric.HeartRate -> R.string.trend_heart_rate
    TrendMetric.Stress -> R.string.trend_stress
    TrendMetric.BodyBattery -> R.string.trend_body_battery
    TrendMetric.Floors -> R.string.trend_floors
    TrendMetric.Distance -> R.string.trend_distance
    TrendMetric.Calories -> R.string.trend_calories
    TrendMetric.Intensity -> R.string.trend_intensity
    TrendMetric.Respiration -> R.string.trend_respiration
    TrendMetric.PulseOx -> R.string.trend_pulse_ox
    TrendMetric.Weight -> R.string.trend_weight
    TrendMetric.Hydration -> R.string.trend_hydration
    TrendMetric.Vo2Max -> R.string.trend_vo2
}

private fun TrendMetric.unitRes(): Int = when (this) {
    TrendMetric.Steps -> R.string.trend_unit_steps
    TrendMetric.HeartRate -> R.string.trend_unit_bpm
    TrendMetric.Stress -> R.string.trend_unit_of_100
    TrendMetric.BodyBattery -> R.string.trend_unit_none
    TrendMetric.Floors -> R.string.trend_unit_floors
    TrendMetric.Distance -> R.string.trend_unit_km
    TrendMetric.Calories -> R.string.trend_unit_kcal
    TrendMetric.Intensity -> R.string.trend_unit_minutes
    TrendMetric.Respiration -> R.string.trend_unit_breaths
    TrendMetric.PulseOx -> R.string.trend_unit_percent
    TrendMetric.Weight -> R.string.trend_unit_kg
    TrendMetric.Hydration -> R.string.trend_unit_ml
    TrendMetric.Vo2Max -> R.string.trend_unit_vo2
}

private fun TrendMetric.bestLabelRes(): Int = when (this) {
    TrendMetric.Stress -> R.string.trends_calmest
    TrendMetric.HeartRate, TrendMetric.Weight, TrendMetric.Respiration -> R.string.trends_lowest
    else -> R.string.trends_best
}
