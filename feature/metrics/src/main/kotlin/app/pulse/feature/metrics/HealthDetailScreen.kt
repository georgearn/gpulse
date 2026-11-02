package app.pulse.feature.metrics

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.pulse.core.designsystem.component.BarChart
import app.pulse.core.designsystem.component.LineChart
import app.pulse.core.designsystem.component.PulseCard
import app.pulse.core.designsystem.component.PulseSegmentedTabs
import app.pulse.core.designsystem.component.ScreenHeader
import app.pulse.core.designsystem.format.appLocale
import app.pulse.core.model.HealthTopic
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

@Composable
fun HealthDetailRoute(onBack: () -> Unit, modifier: Modifier = Modifier) {
    val viewModel: HealthDetailViewModel = hiltViewModel()
    val state by viewModel.state.collectAsStateWithLifecycle()
    Column(
        modifier = modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        ScreenHeader(stringResource(state.topic.titleRes), onBack = onBack)
        if (state.topic != HealthTopic.FitnessAge) {
            PulseSegmentedTabs(
                options = listOf(R.string.range_week, R.string.range_month, R.string.range_quarter).map { stringResource(it) },
                selectedIndex = state.range.ordinal,
                onSelect = { viewModel.onRange(HealthRange.entries[it]) },
            )
        }
        when (state.topic) {
            HealthTopic.Activity -> ActivityDetail(state, viewModel::onSelect)
            HealthTopic.Heart -> HeartDetail(state, viewModel::onSelect)
            HealthTopic.Stress -> StressDetail(state, viewModel::onSelect)
            HealthTopic.Breathing -> BreathingDetail(state, viewModel::onSelect)
            HealthTopic.Hydration -> HydrationDetail(state, viewModel::onSelect)
            HealthTopic.Sleep -> SleepDetail(state, viewModel::onSelect)
            HealthTopic.Hrv -> HrvDetail(state)
            HealthTopic.Weight -> WeightDetail(state)
            HealthTopic.Nutrition -> NutritionDetail(state, viewModel::onSelect)
            HealthTopic.FitnessAge -> FitnessAgeDetail(state)
        }
    }
}

/** What a chart's values add up to over the range: the mean, and the lowest and highest day. */
@Composable
internal fun RangeStats(values: List<Float?>, format: @Composable (Float) -> String) {
    val present = values.filterNotNull()
    if (present.isEmpty()) return
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        StatBlock(stringResource(R.string.stat_average), format(present.average().toFloat()))
        StatBlock(stringResource(R.string.stat_lowest), format(present.min()))
        StatBlock(stringResource(R.string.stat_highest), format(present.max()))
    }
}

@Composable
internal fun StatBlock(label: String, value: String, modifier: Modifier = Modifier) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, style = MaterialTheme.typography.titleLarge)
    }
}

/** A bar chart over the range's days with its day labels, the selected day marked, and the range statistics under it. */
@Composable
internal fun DayBars(
    state: DetailUiState,
    values: List<Float?>,
    goal: Float?,
    onSelect: (LocalDate) -> Unit,
    format: @Composable (Float) -> String,
) {
    if (values.all { it == null }) {
        NoData()
        return
    }
    PulseCard(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            BarChart(
                values = values,
                goal = goal,
                selectedIndex = state.dates.indexOf(state.selected).takeIf { it >= 0 } ?: state.dates.lastIndex,
                onSelect = { onSelect(state.dates[it]) },
                color = MaterialTheme.colorScheme.primary,
            )
            DateCaption(state, values, format)
            RangeStats(values, format)
        }
    }
}

@Composable
internal fun DayLine(state: DetailUiState, values: List<Float?>, invert: Boolean = false, format: @Composable (Float) -> String) {
    if (values.count { it != null } == 0) {
        NoData()
        return
    }
    PulseCard(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            LineChart(values = values, invert = invert, height = 140.dp)
            DateCaption(state, values, format)
            RangeStats(values, format)
        }
    }
}

/** The first and last day of the range, and under them the selected day with its own figure. */
@Composable
private fun DateCaption(state: DetailUiState, values: List<Float?>, format: @Composable (Float) -> String) {
    val short = DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).withLocale(appLocale())
    val long = DateTimeFormatter.ofLocalizedDate(FormatStyle.FULL).withLocale(appLocale())
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(state.dates.first().format(short), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(state.dates.last().format(short), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        val index = state.dates.indexOf(state.selected).takeIf { it >= 0 } ?: state.dates.lastIndex
        val value = values.getOrNull(index)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(state.dates[index].format(long), style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
            Text(value?.let { format(it) } ?: "–", style = MaterialTheme.typography.titleSmall)
        }
    }
}

@Composable
internal fun NoData() {
    PulseCard(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(stringResource(R.string.no_data_title), style = MaterialTheme.typography.titleMedium)
            Text(stringResource(R.string.no_data_body), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
internal fun FigureRow(label: String, value: String?) {
    if (value == null) return
    Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, style = MaterialTheme.typography.titleSmall)
    }
}
