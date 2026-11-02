package app.pulse.feature.home

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.FilterChip
import androidx.compose.material3.LinearProgressIndicator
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
import androidx.compose.ui.graphics.StrokeCap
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
            Row(
                modifier = Modifier.fillMaxWidth().clickable(onClick = onOpenActivity),
                horizontalArrangement = Arrangement.spacedBy(20.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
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
                    LinearProgressIndicator(
                        progress = { (state.intensityWeek.toFloat() / state.intensityGoal).coerceIn(0f, 1f) },
                        modifier = Modifier.fillMaxWidth(),
                        color = MaterialTheme.accent,
                        strokeCap = StrokeCap.Butt,
                        gapSize = 0.dp,
                        drawStopIndicator = {},
                    )
                }
            }
            if (state.charts.isNotEmpty()) HeroCharts(state)
        }
    }
}

@Composable
private fun HeroCharts(state: HomeUiState) {
    var chosen by rememberSaveable { mutableStateOf(HeroChart.Steps.name) }
    val data = state.charts.firstOrNull { it.chart.name == chosen } ?: state.charts.first()
    var selected by remember(data.chart) { mutableIntStateOf(data.values.indexOfLast { it != null }.coerceAtLeast(0)) }
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            state.charts.forEach { item ->
                FilterChip(selected = item.chart == data.chart, onClick = { chosen = item.chart.name }, label = { Text(chartLabel(item.chart)) })
            }
        }
        val goal = if (data.chart == HeroChart.Steps) state.today?.stepGoal?.toFloat() else null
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
    HeroChart.Sleep -> formatDuration(value.toInt())
    HeroChart.Weight -> formatWeight(value.toDouble())
}
