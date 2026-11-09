package app.pulse.feature.home

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Stairs
import androidx.compose.material.icons.outlined.DirectionsWalk
import androidx.compose.material.icons.outlined.LocalFireDepartment
import androidx.compose.material3.Icon
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import app.pulse.core.designsystem.theme.metricColors
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import app.pulse.core.designsystem.component.BarChart
import app.pulse.core.designsystem.component.LineChart
import app.pulse.core.designsystem.component.ProgressRing
import app.pulse.core.designsystem.component.PulseCard
import app.pulse.core.designsystem.format.appLocale
import app.pulse.core.designsystem.format.formatDistance
import app.pulse.core.designsystem.format.formatDuration
import app.pulse.core.designsystem.format.formatNumber
import app.pulse.core.designsystem.format.formatWeight
import app.pulse.core.designsystem.format.labelRes
import app.pulse.core.designsystem.theme.accent
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

/**
 * The top card: today's steps against the goal with the day's other totals, then a chart of the last two weeks that
 * switches between every kind of data the account has.
 */
@Composable
internal fun HeroCard(state: HomeUiState, onOpenActivity: () -> Unit) {
    val today = state.today
    val steps = today?.steps
    val goal = today?.stepGoal
    PulseCard(modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            val progress = if (steps != null && goal != null && goal > 0) steps.toFloat() / goal else 0f
            val metrics = MaterialTheme.metricColors
            Row(
                modifier = Modifier.fillMaxWidth().height(IntrinsicSize.Min).clickable(onClick = onOpenActivity),
                horizontalArrangement = Arrangement.spacedBy(14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                ProgressRing(progress = progress, size = 132.dp, strokeWidth = 14.dp, color = MaterialTheme.accent) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("${(progress * 100).toInt()}%", style = MaterialTheme.typography.headlineMedium)
                        Text(stringResource(R.string.home_daily_goal), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.weight(1f)) {
                    HeroStat(Icons.Outlined.DirectionsWalk, metrics.steps, stringResource(R.string.home_steps), steps?.let(::formatNumber) ?: "–", goal?.let { stringResource(R.string.home_steps_goal, formatNumber(it)) })
                    today?.floorsUp?.let { HeroStat(Icons.Outlined.Stairs, metrics.hrv, stringResource(R.string.home_floors), it.toString(), null) }
                    today?.caloriesActive?.let { HeroStat(Icons.Outlined.LocalFireDepartment, metrics.heartRate, stringResource(R.string.home_active_calories), formatNumber(it), null) }
                }
            }
            val extras = listOfNotNull(
                today?.distanceMeters?.let { stringResource(R.string.home_distance) to formatDistance(it) },
                state.intensityWeek?.let { stringResource(R.string.home_intensity_week) to stringResource(R.string.home_intensity_value, it, state.intensityGoal ?: 0) }?.takeIf { state.intensityGoal != null && state.intensityGoal > 0 },
            )
            if (extras.isNotEmpty()) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(24.dp)) {
                    extras.forEach { (label, value) ->
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(value, style = MaterialTheme.typography.titleSmall)
                        }
                    }
                }
            }
            // The tiles below already chart every health feature, so the hero covers only the daily activity totals.
            val heroCharts = state.charts.filter { it.chart.feature == null }
            if (heroCharts.isNotEmpty()) HeroCharts(heroCharts, state.today?.stepGoal)
        }
    }
}

/** A small tinted card beside the ring: icon, label, the figure and what it is measured against. */
@Composable
private fun HeroStat(icon: ImageVector, tint: Color, label: String, value: String, note: String?) {
    Row(
        Modifier.fillMaxWidth().background(tint.copy(alpha = 0.14f), MaterialTheme.shapes.small).padding(horizontal = 10.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(20.dp))
        Column(Modifier.weight(1f)) {
            Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.Bottom) {
                Text(value, style = MaterialTheme.typography.titleMedium)
                if (note != null) Text(note, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(bottom = 2.dp))
            }
        }
    }
}

@Composable
private fun HeroCharts(charts: List<HeroChartData>, stepGoal: Int?) {
    var chosen by rememberSaveable { mutableStateOf(HeroChart.Steps.name) }
    val data = charts.firstOrNull { it.chart.name == chosen } ?: charts.first()
    var selected by remember(data.chart) { mutableIntStateOf(data.values.indexOfLast { it != null }.coerceAtLeast(0)) }
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            charts.forEach { item ->
                FilterChip(selected = item.chart == data.chart, onClick = { chosen = item.chart.name }, label = { Text(chartLabel(item.chart)) })
            }
        }
        val goal = if (data.chart == HeroChart.Steps) stepGoal?.toFloat() else null
        if (data.chart.line) {
            LineChart(data.values, height = 110.dp, selectedIndex = selected, onSelect = { selected = it })
        } else {
            BarChart(data.values, goal = goal, selectedIndex = selected, onSelect = { selected = it }, height = 110.dp)
        }
        val date = data.dates.getOrNull(selected)?.format(DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).withLocale(appLocale()))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(date.orEmpty(), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(data.values.getOrNull(selected)?.let { chartValue(data.chart, it) } ?: "–", style = MaterialTheme.typography.titleSmall)
        }
    }
}

@Composable
private fun chartLabel(chart: HeroChart): String = when (chart) {
    HeroChart.Steps -> stringResource(R.string.hero_chart_steps)
    HeroChart.Calories -> stringResource(R.string.hero_chart_calories)
    HeroChart.Intensity -> stringResource(R.string.hero_chart_intensity)
    else -> stringResource(chart.feature!!.labelRes)
}

@Composable
private fun chartValue(chart: HeroChart, value: Float): String = when (chart) {
    HeroChart.Steps -> formatNumber(value.toInt())
    HeroChart.Calories -> stringResource(R.string.hero_value_kcal, formatNumber(value.toInt()))
    HeroChart.Intensity -> stringResource(R.string.hero_value_minutes, value.toInt())
    HeroChart.Heart -> stringResource(R.string.home_bpm_value, value.toInt())
    HeroChart.Stress -> value.toInt().toString()
    HeroChart.Breathing -> stringResource(R.string.home_breathing_value, value.toInt())
    HeroChart.Hydration -> stringResource(R.string.home_hydration_ml, value.toInt())
    HeroChart.BodyBattery -> value.toInt().toString()
    HeroChart.Sleep -> formatDuration(value.toInt())
    HeroChart.Weight -> formatWeight(value.toDouble())
}
