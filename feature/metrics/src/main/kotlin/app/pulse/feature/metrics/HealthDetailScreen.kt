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
import app.pulse.core.designsystem.component.TrendChart
import app.pulse.core.designsystem.component.PulseCard
import app.pulse.core.designsystem.component.PulseSegmentedTabs
import app.pulse.core.designsystem.component.ScreenHeader
import app.pulse.core.designsystem.format.appLocale
import app.pulse.core.model.HealthTopic
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

/** What a tap on a chart does: choose that day. Provided once by the detail screen so every chart below it can use it. */
internal val LocalSelectDay = androidx.compose.runtime.staticCompositionLocalOf<(LocalDate) -> Unit> { {} }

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
        androidx.compose.runtime.CompositionLocalProvider(LocalSelectDay provides viewModel::onSelect) {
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
            HealthTopic.BodyBattery -> BodyBatteryDetail(state)
        }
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
        Text(value, style = MaterialTheme.typography.titleMedium)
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
                xLabels = axisDates(state.dates),
                yFormat = format,
            )
            DateCaption(state, values, format)
            RangeStats(values, format)
        }
    }
}

@Composable
internal fun DayLine(state: DetailUiState, values: List<Float?>, format: @Composable (Float) -> String) {
    if (values.count { it != null } == 0) {
        NoData()
        return
    }
    PulseCard(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            val onSelect = LocalSelectDay.current
            TrendChart(
                values = values,
                xLabels = axisDates(state.dates),
                yFormat = format,
                selectedIndex = state.dates.indexOf(state.selected).takeIf { it >= 0 } ?: state.dates.lastIndex,
                onSelect = { onSelect(state.dates[it]) },
            )
            DateCaption(state, values, format)
            RangeStats(values, format)
        }
    }
}

/** The selected day with its own figure; the range itself is already chosen in the tabs above. */
@Composable
private fun DateCaption(state: DetailUiState, values: List<Float?>, format: @Composable (Float) -> String) {
    val long = DateTimeFormatter.ofLocalizedDate(FormatStyle.FULL).withLocale(appLocale())
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        val index = state.dates.indexOf(state.selected).takeIf { it >= 0 } ?: state.dates.lastIndex
        val value = values.getOrNull(index)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(state.dates[index].format(long), style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
            Text(value?.let { format(it) } ?: stringResource(R.string.no_reading), style = MaterialTheme.typography.titleSmall)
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

/** Day and month only, in the app's language, for the dates under a chart; the year adds nothing within a quarter. */
internal fun axisDates(dates: List<LocalDate>): List<String> {
    val locale = java.util.Locale.getDefault()
    val formatter = DateTimeFormatter.ofPattern(android.text.format.DateFormat.getBestDateTimePattern(locale, "MMMd"), locale)
    return dates.map { it.format(formatter) }
}
