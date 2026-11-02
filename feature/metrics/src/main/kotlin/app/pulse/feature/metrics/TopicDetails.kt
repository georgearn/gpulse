package app.pulse.feature.metrics

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.background
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import app.pulse.core.designsystem.component.PulseCard
import app.pulse.core.designsystem.component.SectionLabel
import app.pulse.core.designsystem.format.appLocale
import app.pulse.core.designsystem.format.formatDecimal
import app.pulse.core.designsystem.format.formatDistance
import app.pulse.core.designsystem.format.formatDuration
import app.pulse.core.designsystem.format.formatNumber
import app.pulse.core.designsystem.format.formatWeight
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import kotlin.math.roundToInt

private fun DetailUiState.dayOf(date: LocalDate) = days.getOrNull(dates.indexOf(date))

@Composable
internal fun ActivityDetail(state: DetailUiState, onSelect: (LocalDate) -> Unit) {
    val steps = state.days.map { it?.steps?.toFloat() }
    DayBars(state, steps, state.days.lastOrNull { it?.stepGoal != null }?.stepGoal?.toFloat(), onSelect) { formatNumber(it.roundToInt()) }
    val day = state.dayOf(state.selected)
    if (day != null) {
        PulseCard(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp)) {
                FigureRow(stringResource(R.string.act_steps), day.steps?.let(::formatNumber))
                FigureRow(stringResource(R.string.act_distance), day.distanceMeters?.let { formatDistance(it) })
                FigureRow(stringResource(R.string.act_floors), day.floorsUp?.toString())
                FigureRow(stringResource(R.string.act_calories_total), day.caloriesTotal?.let(::formatNumber))
                FigureRow(stringResource(R.string.act_calories_active), day.caloriesActive?.let(::formatNumber))
                FigureRow(stringResource(R.string.act_calories_resting), day.caloriesResting?.let(::formatNumber))
                FigureRow(stringResource(R.string.act_intensity), day.intensityMinutes?.toString())
            }
        }
    }
}

@Composable
internal fun HeartDetail(state: DetailUiState, onSelect: (LocalDate) -> Unit) {
    DayLine(state, state.days.map { it?.restingHeartRate?.toFloat() }) { "${it.roundToInt()} bpm" }
    val day = state.dayOf(state.selected)
    if (day?.restingHeartRate != null) {
        PulseCard(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp)) {
                FigureRow(stringResource(R.string.heart_resting), "${day.restingHeartRate} bpm")
                FigureRow(stringResource(R.string.heart_day_range), if (day.minHeartRate != null && day.maxHeartRate != null) "${day.minHeartRate} - ${day.maxHeartRate} bpm" else null)
            }
        }
    }
}

@Composable
internal fun StressDetail(state: DetailUiState, onSelect: (LocalDate) -> Unit) {
    DayBars(state, state.days.map { it?.stressAverage?.toFloat() }, null, onSelect) { it.roundToInt().toString() }
    val day = state.dayOf(state.selected) ?: return
    if (day.stressAverage == null) return
    PulseCard(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            FigureRow(stringResource(R.string.stress_average), day.stressAverage.toString())
            FigureRow(stringResource(R.string.stress_max), day.stressMax?.toString())
            val shares = listOf(
                R.string.stress_rest to day.stressRestShare,
                R.string.stress_low to day.stressLowShare,
                R.string.stress_medium to day.stressMediumShare,
                R.string.stress_high to day.stressHighShare,
            )
            if (shares.any { (it.second ?: 0.0) > 0 }) {
                Text(stringResource(R.string.stress_distribution), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                shares.forEach { (label, share) -> ShareBar(stringResource(label), share ?: 0.0) }
            }
        }
    }
}

@Composable
private fun ShareBar(label: String, share: Double) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = androidx.compose.ui.Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(label, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(end = 4.dp).then(Modifier.weight(0.3f)))
        Box(Modifier.weight(0.55f).height(8.dp).background(MaterialTheme.colorScheme.surfaceVariant)) {
            Box(Modifier.fillMaxWidth(share.toFloat().coerceIn(0f, 1f)).height(8.dp).background(MaterialTheme.colorScheme.primary))
        }
        Text("${(share * 100).roundToInt()}%", style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(0.15f))
    }
}

@Composable
internal fun BreathingDetail(state: DetailUiState, onSelect: (LocalDate) -> Unit) {
    val breaths = state.days.map { it?.respirationAverage?.toFloat() }
    val spo2 = state.days.map { it?.spo2Average?.toFloat() }
    if (breaths.all { it == null } && spo2.all { it == null }) {
        NoData()
        return
    }
    if (breaths.any { it != null }) {
        SectionLabel(stringResource(R.string.breathing_respiration))
        DayLine(state, breaths) { it.roundToInt().toString() }
    }
    if (spo2.any { it != null }) {
        SectionLabel(stringResource(R.string.breathing_spo2))
        DayLine(state, spo2) { "${it.roundToInt()}%" }
    }
}

@Composable
internal fun HydrationDetail(state: DetailUiState, onSelect: (LocalDate) -> Unit) {
    val consumed = state.days.map { it?.hydrationMl?.takeIf { ml -> ml > 0 }?.toFloat() }
    DayBars(state, consumed, state.days.lastOrNull { it?.hydrationGoalMl != null }?.hydrationGoalMl?.toFloat(), onSelect) {
        stringResource(R.string.hydration_ml, it.roundToInt())
    }
}

@Composable
internal fun SleepDetail(state: DetailUiState, onSelect: (LocalDate) -> Unit) {
    if (state.sleep.isEmpty()) {
        NoData()
        return
    }
    val byDate = state.sleep.associateBy { it.date }
    val hours = state.dates.map { byDate[it]?.totalSeconds?.toFloat() }
    DayBars(state, hours, null, onSelect) { formatDuration(it.roundToInt()) }
    val night = byDate[state.selected] ?: state.sleep.last()
    PulseCard(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            FigureRow(stringResource(R.string.sleep_total), formatDuration(night.totalSeconds))
            val stages = listOf(
                R.string.sleep_deep to night.deepSeconds,
                R.string.sleep_light to night.lightSeconds,
                R.string.sleep_rem to night.remSeconds,
                R.string.sleep_awake to night.awakeSeconds,
            )
            stages.forEach { (label, seconds) ->
                if (seconds != null) ShareBar(stringResource(label), seconds.toDouble() / night.totalSeconds)
            }
            FigureRow(stringResource(R.string.sleep_awakenings), night.awakeCount?.toString())
            FigureRow(stringResource(R.string.sleep_heart_rate), night.averageHeartRate?.let { "$it bpm" })
            FigureRow(stringResource(R.string.sleep_spo2), night.averageSpo2?.let { "$it%" })
            FigureRow(stringResource(R.string.sleep_respiration), night.averageRespiration?.toString())
            FigureRow(stringResource(R.string.sleep_stress), night.averageStress?.toString())
            FigureRow(stringResource(R.string.sleep_need), night.sleepNeedMinutes?.let { formatDuration(it * 60) })
        }
    }
}

@Composable
internal fun HrvDetail(state: DetailUiState) {
    if (state.hrv.isEmpty()) {
        NoData()
        return
    }
    val byDate = state.hrv.associateBy { it.date }
    DayLine(state, state.dates.map { byDate[it]?.lastNightAverage?.toFloat() }) { stringResource(R.string.hrv_value, it.roundToInt()) }
    val latest = state.hrv.last()
    PulseCard(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp)) {
            FigureRow(stringResource(R.string.hrv_last_night), latest.lastNightAverage?.let { stringResource(R.string.hrv_value, it) })
            FigureRow(stringResource(R.string.hrv_weekly), latest.weeklyAverage?.let { stringResource(R.string.hrv_value, it) })
            FigureRow(stringResource(R.string.hrv_baseline), if (latest.baselineLow != null && latest.baselineHigh != null) "${latest.baselineLow} - ${latest.baselineHigh} ms" else null)
            FigureRow(stringResource(R.string.hrv_status), latest.status?.lowercase()?.replace('_', ' '))
        }
    }
}

@Composable
internal fun WeightDetail(state: DetailUiState) {
    if (state.weight.isEmpty()) {
        NoData()
        return
    }
    DayLine(state, state.weight.map { it.kg.toFloat() }.let { series -> if (series.size >= 2) series else series + series }, format = { formatWeight(it.toDouble()) })
    val latest = state.weight.last()
    PulseCard(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp)) {
            FigureRow(stringResource(R.string.weight_entries), formatWeight(latest.kg))
            FigureRow(stringResource(R.string.weight_bmi), latest.bmi?.let { formatDecimal(it) })
            FigureRow(stringResource(R.string.weight_body_fat), latest.bodyFatPercent?.let { "${formatDecimal(it)}%" })
            FigureRow(stringResource(R.string.weight_body_water), latest.bodyWaterPercent?.let { "${formatDecimal(it)}%" })
            FigureRow(stringResource(R.string.weight_muscle), latest.muscleKg?.let { formatWeight(it) })
            FigureRow(stringResource(R.string.weight_bone), latest.boneKg?.let { formatWeight(it) })
        }
    }
    val formatter = DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).withLocale(appLocale())
    SectionLabel(stringResource(R.string.weight_entries))
    PulseCard(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp)) {
            state.weight.asReversed().take(WEIGHT_ROWS).forEach { entry -> FigureRow(entry.date.format(formatter), formatWeight(entry.kg)) }
        }
    }
}

private const val WEIGHT_ROWS = 12

@Composable
internal fun NutritionDetail(state: DetailUiState, onSelect: (LocalDate) -> Unit) {
    if (state.nutrition.isEmpty()) {
        NoData()
        return
    }
    val byDate = state.nutrition.associateBy { it.date }
    DayBars(state, state.dates.map { byDate[it]?.calories?.toFloat() }, null, onSelect) { stringResource(R.string.nutrition_item_calories, it.roundToInt()) }
    val day = byDate[state.selected] ?: state.nutrition.last()
    SectionLabel(stringResource(R.string.nutrition_items))
    PulseCard(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp)) {
            day.items.forEach { item -> FigureRow(item.name, item.calories?.let { stringResource(R.string.nutrition_item_calories, it) }) }
        }
    }
}

@Composable
internal fun FitnessAgeDetail(state: DetailUiState) {
    val age = state.fitnessAge
    if (age == null) {
        NoData()
        return
    }
    PulseCard(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(stringResource(R.string.fitness_age_now), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(stringResource(R.string.years_value, formatDecimal(age.fitnessAge, 1)), style = MaterialTheme.typography.displaySmall)
            FigureRow(stringResource(R.string.fitness_age_actual), age.chronologicalAge?.toString())
            FigureRow(stringResource(R.string.fitness_age_achievable), age.achievableAge?.let { formatDecimal(it, 1) })
            FigureRow(stringResource(R.string.fitness_age_previous), age.previousAge?.let { formatDecimal(it, 1) })
        }
    }
    SectionLabel(stringResource(R.string.fitness_age_factors))
    PulseCard(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp)) {
            age.factors.forEach { factor ->
                val name = when (factor.key) {
                    "bmi" -> R.string.fitness_factor_bmi
                    "rhr" -> R.string.fitness_factor_rhr
                    "vigorousDaysAvg" -> R.string.fitness_factor_vigorous_days
                    "vigorousMinutesAvg" -> R.string.fitness_factor_vigorous_minutes
                    else -> null
                } ?: return@forEach
                val value = factor.value?.let { formatDecimal(it, 1) } ?: return@forEach
                FigureRow(stringResource(name), stringResource(R.string.fitness_factor_value, value, factor.target?.let { formatDecimal(it, 0) } ?: "–"))
            }
        }
    }
}
