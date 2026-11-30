package app.pulse.feature.metrics

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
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
import app.pulse.core.designsystem.theme.metricColors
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
                FigureRow(stringResource(R.string.act_distance), day.distanceMeters?.let { formatDistance(it) })
                FigureRow(stringResource(R.string.act_floors), day.floorsUp?.toString())
                FigureRow(stringResource(R.string.act_calories_total), day.caloriesTotal?.let(::formatNumber))
                FigureRow(stringResource(R.string.act_calories_active), day.caloriesActive?.let(::formatNumber))
                FigureRow(stringResource(R.string.act_calories_resting), day.caloriesResting?.let(::formatNumber))
                FigureRow(stringResource(R.string.act_floors_down), day.floorsDown?.toString())
                FigureRow(stringResource(R.string.act_intensity), day.intensityMinutes?.toString())
                FigureRow(stringResource(R.string.act_moderate), day.moderateMinutes?.let { stringResource(R.string.act_minutes, it) })
                FigureRow(stringResource(R.string.act_vigorous), day.vigorousMinutes?.let { stringResource(R.string.act_minutes, it) })
                FigureRow(stringResource(R.string.act_worn), day.wornSeconds?.takeIf { it > 0 }?.let { formatDuration(it) })
            }
        }
    }
}

@Composable
internal fun HeartDetail(state: DetailUiState, onSelect: (LocalDate) -> Unit) {
    val resting = state.days.map { it?.restingHeartRate?.toFloat() }
    if (resting.all { it == null } && state.days.all { it?.maxHeartRate == null }) {
        NoData()
        return
    }
    SectionLabel(stringResource(R.string.heart_resting))
    DayLine(state, resting) { "${it.roundToInt()} bpm" }
    val day = state.dayOf(state.selected)
    val zones = state.zones
    if (day?.minHeartRate != null && day.maxHeartRate != null) {
        PulseCard(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(stringResource(R.string.heart_day_range), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Row(verticalAlignment = androidx.compose.ui.Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("${day.minHeartRate} - ${day.maxHeartRate}", style = MaterialTheme.typography.headlineSmall)
                    Text("bpm", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(bottom = 3.dp))
                }
                if (zones?.maxHeartRate != null && zones.floors.size >= ZONE_COUNT) ZoneRangeBar(zones, day.minHeartRate!!, day.maxHeartRate!!)
                val others = state.days.filter { it != null && it.date != day.date }.mapNotNull { it?.restingHeartRate }
                val rest = day.restingHeartRate
                if (rest != null && others.isNotEmpty()) {
                    val diff = rest - others.average().roundToInt()
                    FigureRow(stringResource(R.string.heart_resting_vs), when {
                        diff == 0 -> stringResource(R.string.stress_same)
                        diff > 0 -> stringResource(R.string.heart_higher, diff)
                        else -> stringResource(R.string.heart_lower, -diff)
                    })
                }
            }
        }
    }
    val workoutsWithHeart = state.activities.filter { it.averageHeartRate != null }
    val zoneSeconds = (0 until ZONE_COUNT).map { zone -> state.activities.sumOf { it.heartRateZoneSeconds.getOrNull(zone) ?: 0.0 } }
    if (zoneSeconds.sum() > 0) {
        SectionLabel(stringResource(R.string.heart_training))
        PulseCard(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                val total = zoneSeconds.sum()
                zoneSeconds.forEachIndexed { index, seconds ->
                    val floor = zones?.floors?.getOrNull(index)
                    val ceiling = zones?.floors?.getOrNull(index + 1)?.minus(1) ?: zones?.maxHeartRate
                    Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Column(Modifier.width(84.dp)) {
                            Text(stringResource(R.string.heart_zone, index + 1), style = MaterialTheme.typography.bodyMedium)
                            if (floor != null && ceiling != null) Text("$floor-$ceiling", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Box(Modifier.weight(1f).height(10.dp).background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))) {
                            Box(Modifier.fillMaxWidth((seconds / total).toFloat().coerceIn(0f, 1f)).fillMaxHeight().background(zoneColor(index)))
                        }
                        Text(formatDuration(seconds.roundToInt()), style = MaterialTheme.typography.titleSmall, modifier = Modifier.width(64.dp), textAlign = androidx.compose.ui.text.style.TextAlign.End)
                    }
                }
                val average = workoutsWithHeart.mapNotNull { it.averageHeartRate }.average().takeIf { !it.isNaN() }?.roundToInt()
                FigureRow(stringResource(R.string.heart_workout_average), average?.let { "$it bpm" })
                FigureRow(stringResource(R.string.heart_workout_max), state.activities.mapNotNull { it.maxHeartRate }.maxOrNull()?.let { "$it bpm" })
                FigureRow(stringResource(R.string.heart_max), zones?.maxHeartRate?.let { "$it bpm" })
                FigureRow(stringResource(R.string.heart_threshold), zones?.lactateThreshold?.let { "$it bpm" })
            }
        }
    }
    // With workout time shown, the ranges are already under each zone above; the table is only for when there is none.
    if (zoneSeconds.sum() <= 0 && zones != null && (zones.maxHeartRate != null || zones.floors.isNotEmpty())) {
        SectionLabel(stringResource(R.string.heart_zones_title))
        PulseCard(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp)) {
                zones.floors.take(ZONE_COUNT).forEachIndexed { index, floor ->
                    val ceiling = zones.floors.getOrNull(index + 1)?.minus(1) ?: zones.maxHeartRate
                    Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = androidx.compose.ui.Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Box(Modifier.size(10.dp).background(zoneColor(index)))
                        Text(stringResource(R.string.heart_zone, index + 1), style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                        Text(if (ceiling != null) "$floor - $ceiling bpm" else "$floor+ bpm", style = MaterialTheme.typography.titleSmall)
                    }
                }
                FigureRow(stringResource(R.string.heart_max), zones.maxHeartRate?.let { "$it bpm" })
                FigureRow(stringResource(R.string.heart_threshold), zones.lactateThreshold?.let { "$it bpm" })
            }
        }
    }
}

private const val ZONE_COUNT = 5

/** Zone colours from easy to hardest, the same cool-to-hot order Garmin uses. */
private fun zoneColor(index: Int) = when (index) {
    0 -> androidx.compose.ui.graphics.Color(0xFF9AA5B1)
    1 -> androidx.compose.ui.graphics.Color(0xFF4F8DF7)
    2 -> androidx.compose.ui.graphics.Color(0xFF3FB06B)
    3 -> androidx.compose.ui.graphics.Color(0xFFF08A24)
    else -> androidx.compose.ui.graphics.Color(0xFFE5483D)
}

/** The five heart rate zones as bands from the lowest zone floor to the maximum, with the day's lowest-to-highest span marked on top. */
@Composable
private fun ZoneRangeBar(zones: app.pulse.core.model.HeartRateZones, low: Int, high: Int) {
    val max = zones.maxHeartRate ?: return
    val start = zones.floors.first().coerceAtMost(low)
    val span = (max - start).coerceAtLeast(1).toFloat()
    val track = MaterialTheme.colorScheme.onSurface
    Box(Modifier.fillMaxWidth().height(14.dp)) {
        Row(Modifier.fillMaxSize()) {
            (0 until ZONE_COUNT).forEach { index ->
                val from = zones.floors[index].coerceAtLeast(start)
                val to = zones.floors.getOrNull(index + 1) ?: max
                Box(Modifier.weight(((to - from).coerceAtLeast(1)).toFloat()).fillMaxHeight().background(zoneColor(index).copy(alpha = 0.4f)))
            }
        }
        androidx.compose.foundation.Canvas(Modifier.fillMaxSize()) {
            fun x(value: Int) = size.width * ((value - start) / span).coerceIn(0f, 1f)
            drawRect(track, androidx.compose.ui.geometry.Offset(x(low), size.height * 0.35f), androidx.compose.ui.geometry.Size((x(high) - x(low)).coerceAtLeast(3.dp.toPx()), size.height * 0.3f))
        }
    }
}

@Composable
internal fun StressDetail(state: DetailUiState, onSelect: (LocalDate) -> Unit) {
    DayBars(state, state.days.map { it?.stressAverage?.toFloat() }, null, onSelect) { it.roundToInt().toString() }
    val day = state.dayOf(state.selected) ?: return
    val average = day.stressAverage ?: return
    val level = stressLevelOf(average)
    val levelColor = stressColor(level)
    val others = state.days.filter { it != null && it.date != day.date }.mapNotNull { it?.stressAverage }
    PulseCard(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(verticalAlignment = androidx.compose.ui.Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(average.toString(), style = MaterialTheme.typography.displaySmall)
                Text(stringResource(stressLevelLabel(level)), style = MaterialTheme.typography.titleMedium, color = levelColor, modifier = Modifier.padding(bottom = 6.dp))
            }
            StressScale(average, day.stressMax)
            Text(stringResource(stressLevelHint(level)), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            if (others.isNotEmpty()) {
                val typical = others.average()
                val diff = (average - typical).roundToInt()
                FigureRow(stringResource(R.string.stress_typical), typical.roundToInt().toString())
                FigureRow(
                    stringResource(R.string.stress_versus),
                    when {
                        diff == 0 -> stringResource(R.string.stress_same)
                        diff > 0 -> stringResource(R.string.stress_higher, diff)
                        else -> stringResource(R.string.stress_lower, -diff)
                    },
                )
            }
            FigureRow(stringResource(R.string.stress_peak), day.stressMax?.toString())
        }
    }
    val zones = listOf(
        StressZone(R.string.stress_rest, day.stressRestShare, day.stressRestMs, stressColor(StressLevel.Rest)),
        StressZone(R.string.stress_low, day.stressLowShare, day.stressLowMs, stressColor(StressLevel.Low)),
        StressZone(R.string.stress_medium, day.stressMediumShare, day.stressMediumMs, stressColor(StressLevel.Medium)),
        StressZone(R.string.stress_high, day.stressHighShare, day.stressHighMs, stressColor(StressLevel.High)),
    )
    if (zones.any { (it.share ?: 0.0) > 0 || (it.millis ?: 0) > 0 }) {
        SectionLabel(stringResource(R.string.stress_distribution))
        PulseCard(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(Modifier.fillMaxWidth().height(14.dp)) {
                    zones.forEach { zone ->
                        val weight = (zone.share ?: 0.0).toFloat()
                        if (weight > 0f) Box(Modifier.weight(weight).fillMaxHeight().background(zone.color))
                    }
                }
                zones.forEach { zone -> StressZoneRow(zone) }
            }
        }
    }
    SectionLabel(stringResource(R.string.stress_scale))
    PulseCard(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(stringResource(R.string.stress_scale_intro), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            StressLevel.entries.forEach { entry ->
                Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Box(Modifier.size(10.dp).background(stressColor(entry)))
                    Text(stringResource(stressLevelLabel(entry)), style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                    Text(stressRange(entry), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}

private enum class StressLevel(val from: Int, val to: Int) { Rest(0, 25), Low(26, 50), Medium(51, 75), High(76, 100) }

private class StressZone(val label: Int, val share: Double?, val millis: Long?, val color: androidx.compose.ui.graphics.Color)

private fun stressLevelOf(value: Int) = StressLevel.entries.firstOrNull { value <= it.to } ?: StressLevel.High

private fun stressRange(level: StressLevel) = "${level.from} - ${level.to}"

private fun stressLevelLabel(level: StressLevel) = when (level) {
    StressLevel.Rest -> R.string.stress_rest
    StressLevel.Low -> R.string.stress_low
    StressLevel.Medium -> R.string.stress_medium
    StressLevel.High -> R.string.stress_high
}

private fun stressLevelHint(level: StressLevel) = when (level) {
    StressLevel.Rest -> R.string.stress_hint_rest
    StressLevel.Low -> R.string.stress_hint_low
    StressLevel.Medium -> R.string.stress_hint_medium
    StressLevel.High -> R.string.stress_hint_high
}

@Composable
private fun stressColor(level: StressLevel): androidx.compose.ui.graphics.Color = when (level) {
    StressLevel.Rest -> androidx.compose.ui.graphics.Color(0xFF4F8DF7)
    StressLevel.Low -> androidx.compose.ui.graphics.Color(0xFFF2B33D)
    StressLevel.Medium -> androidx.compose.ui.graphics.Color(0xFFF08A24)
    StressLevel.High -> androidx.compose.ui.graphics.Color(0xFFE5483D)
}

/** The 0-100 scale as four bands with a marker at the day's average and a tick at its highest reading. */
@Composable
private fun StressScale(average: Int, max: Int?) {
    val track = MaterialTheme.colorScheme.onSurface
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Box(Modifier.fillMaxWidth().height(14.dp)) {
            Row(Modifier.fillMaxSize()) {
                StressLevel.entries.forEach { level -> Box(Modifier.weight((level.to - level.from + 1).toFloat()).fillMaxHeight().background(stressColor(level).copy(alpha = 0.45f))) }
            }
            androidx.compose.foundation.Canvas(Modifier.fillMaxSize()) {
                fun x(value: Int) = size.width * (value.coerceIn(0, 100) / 100f)
                max?.let { drawRect(track.copy(alpha = 0.5f), androidx.compose.ui.geometry.Offset(x(it) - 1.dp.toPx(), 0f), androidx.compose.ui.geometry.Size(2.dp.toPx(), size.height)) }
                drawRect(track, androidx.compose.ui.geometry.Offset(x(average) - 2.dp.toPx(), -3.dp.toPx()), androidx.compose.ui.geometry.Size(4.dp.toPx(), size.height + 6.dp.toPx()))
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text("0", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text("100", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun StressZoneRow(zone: StressZone) {
    Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Box(Modifier.size(10.dp).background(zone.color))
        Text(stringResource(zone.label), style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
        zone.millis?.let { Text(formatDuration((it / 1000).toInt()), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant) }
        Text("${((zone.share ?: 0.0) * 100).roundToInt()}%", style = MaterialTheme.typography.titleSmall, modifier = Modifier.width(44.dp), textAlign = androidx.compose.ui.text.style.TextAlign.End)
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
    val day = state.dayOf(state.selected)
    if (day != null && (day.respirationMin != null || day.spo2Min != null)) {
        PulseCard(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp)) {
                FigureRow(stringResource(R.string.breathing_range), if (day.respirationMin != null && day.respirationMax != null) stringResource(R.string.breathing_range_value, day.respirationMin!!, day.respirationMax!!) else null)
                FigureRow(stringResource(R.string.breathing_spo2_lowest), day.spo2Min?.let { "$it%" })
            }
        }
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
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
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
    val lastOfDay = state.weight.associateBy { it.date }
    DayLine(state, state.dates.map { lastOfDay[it]?.kg?.toFloat() }, format = { formatWeight(it.toDouble()) })
    val latest = state.weight.last()
    PulseCard(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp)) {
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
    val color = MaterialTheme.metricColors.fitnessAge
    val actual = age.chronologicalAge?.toDouble()
    val gap = actual?.let { it - age.fitnessAge }
    PulseCard(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(stringResource(R.string.fitness_age_now), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(stringResource(R.string.years_value, formatDecimal(age.fitnessAge, 1)), style = MaterialTheme.typography.displaySmall)
            if (gap != null) {
                val years = formatDecimal(kotlin.math.abs(gap), 1)
                Text(
                    when {
                        gap >= 0.05 -> stringResource(R.string.fitness_age_younger, years)
                        gap <= -0.05 -> stringResource(R.string.fitness_age_older, years)
                        else -> stringResource(R.string.fitness_age_equal)
                    },
                    style = MaterialTheme.typography.titleSmall,
                    color = color,
                )
            }
            val rows = listOfNotNull(
                actual?.let { Triple(R.string.fitness_age_actual, it, MaterialTheme.colorScheme.outline) },
                Triple(R.string.fitness_age_short, age.fitnessAge, color),
                age.achievableAge?.let { Triple(R.string.fitness_age_achievable, it, MaterialTheme.colorScheme.tertiary) },
            )
            val low = (rows.minOf { it.second } - 5).coerceAtLeast(0.0)
            val high = rows.maxOf { it.second } + 2
            rows.forEach { (label, value, tint) ->
                Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(stringResource(label), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.width(92.dp))
                    Box(Modifier.weight(1f).height(10.dp).background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))) {
                        Box(Modifier.fillMaxWidth(((value - low) / (high - low)).toFloat().coerceIn(0.05f, 1f)).fillMaxHeight().background(tint))
                    }
                    Text(formatDecimal(value, 1), style = MaterialTheme.typography.titleSmall, modifier = Modifier.width(44.dp), textAlign = androidx.compose.ui.text.style.TextAlign.End)
                }
            }
        }
    }
    val change = fitnessAgeChange(state.fitnessHistory)
    if (change != null) FitnessAgeChanges(change)
    if (state.fitnessHistory.size >= 2) FitnessAgeTimeline(state.fitnessHistory)
    val vigorousDays = age.factors.firstOrNull { it.key == "vigorousDaysAvg" }
    val vigorousMinutes = age.factors.firstOrNull { it.key == "vigorousMinutesAvg" }
    // Days and minutes share one fitness age at target, so they are one card, not two with the same gain.
    val merged = vigorousDays != null && vigorousMinutes != null
    val known = age.factors.filter { !(merged && it.key == "vigorousDaysAvg") }
        .mapNotNull { factor -> fitnessFactorName(factor.key)?.let { factor to it } }.filter { it.first.value != null }
    if (known.isEmpty()) return
    SectionLabel(stringResource(R.string.fitness_age_factors))
    known.sortedBy { it.first.priority ?: Int.MAX_VALUE }.forEach { (factor, name) ->
        val value = factor.value ?: return@forEach
        val target = factor.target
        val gain = factor.potentialAge?.let { age.fitnessAge - it }?.takeIf { it > 0.05 }
        val onTarget = target != null && factorOnTarget(factor.key, value, target)
        PulseCard(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                    Text(stringResource(if (merged && factor.key == "vigorousMinutesAvg") R.string.fitness_factor_vigorous else name), style = MaterialTheme.typography.titleSmall)
                    Text(
                        when {
                            onTarget -> stringResource(R.string.fitness_factor_on_target)
                            gain != null -> stringResource(R.string.fitness_factor_gain, formatDecimal(gain, 1))
                            else -> ""
                        },
                        style = MaterialTheme.typography.labelMedium,
                        color = if (onTarget) color else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(stringResource(R.string.fitness_factor_now, formatDecimal(value, 1)), style = MaterialTheme.typography.bodyMedium)
                    target?.let { Text(stringResource(if (factor.key == "bmi" || factor.key == "rhr") R.string.fitness_factor_best else R.string.fitness_factor_target, formatDecimal(it, 1)), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                }
                if (target != null && target > 0 && factor.key != "rhr" && factor.key != "bmi") {
                    Box(Modifier.fillMaxWidth().height(8.dp).background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))) {
                        Box(Modifier.fillMaxWidth((value / target).toFloat().coerceIn(0.02f, 1f)).fillMaxHeight().background(color))
                    }
                }
                if (merged && factor.key == "vigorousMinutesAvg" && vigorousDays?.value != null) {
                    val days = vigorousDays.value!!
                    val daysTarget = vigorousDays.target
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(stringResource(R.string.fitness_vigorous_days_now, formatDecimal(days, 1)), style = MaterialTheme.typography.bodyMedium)
                        daysTarget?.let { Text(stringResource(R.string.fitness_factor_target, formatDecimal(it, 1)), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                    }
                    if (daysTarget != null && daysTarget > 0) {
                        Box(Modifier.fillMaxWidth().height(8.dp).background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))) {
                            Box(Modifier.fillMaxWidth((days / daysTarget).toFloat().coerceIn(0.02f, 1f)).fillMaxHeight().background(color))
                        }
                    }
                }
                if (!onTarget && target != null && factor.potentialAge != null && factor.key == "bmi") {
                    FactorSteps(value, target, age.fitnessAge, factor.potentialAge!!, state.weight.lastOrNull()?.kg)
                }
                if (factor.stale) Text(stringResource(R.string.fitness_factor_stale), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

private fun fitnessFactorName(key: String) = when (key) {
    "bmi" -> R.string.fitness_factor_bmi
    "rhr" -> R.string.fitness_factor_rhr
    "vigorousDaysAvg" -> R.string.fitness_factor_vigorous_days
    "vigorousMinutesAvg" -> R.string.fitness_factor_vigorous_minutes
    else -> null
}

/** BMI and resting heart rate are better lower; the two vigorous-activity factors are better higher. */
private fun factorOnTarget(key: String, value: Double, target: Double) = if (key == "bmi" || key == "rhr") value <= target else value >= target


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

/**
 * In-between goals for BMI, at whole points below today, never past Garmin's target, each with the
 * fitness age it would give. The years are worked out in a straight line between today and the target, so they are
 * an estimate, not something Garmin reports. With a weight on record each BMI goal is also shown as a body weight.
 */
@Composable
private fun FactorSteps(value: Double, target: Double, fitnessAge: Double, potentialAge: Double, weightKg: Double?) {
    val total = fitnessAge - potentialAge
    if (total <= 0.05 || value <= target) return
    // Whole BMI points below today, so each step is a goal a person can aim for; the target itself stays in the header.
    val goals = generateSequence(kotlin.math.ceil(value - 1.0)) { it - 1.0 }.takeWhile { it >= target }.take(4).toList()
    if (goals.isEmpty()) return
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        goals.forEach { goal ->
            val share = (value - goal) / (value - target)
            Column(
                Modifier.weight(1f).background(MaterialTheme.metricColors.fitnessAge.copy(alpha = 0.10f + 0.04f * (share * 4).toFloat()), MaterialTheme.shapes.small).padding(vertical = 8.dp),
                horizontalAlignment = androidx.compose.ui.Alignment.CenterHorizontally,
            ) {
                Text(formatDecimal(goal, 1), style = MaterialTheme.typography.titleSmall)
                // BMI is weight over height squared, so today's weight and BMI give the weight each goal means.
                if (weightKg != null) Text(formatWeight(weightKg * goal / value), style = MaterialTheme.typography.labelMedium)
                Text(stringResource(R.string.fitness_step_gain, formatDecimal(total * share, 1)), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
internal fun BodyBatteryDetail(state: DetailUiState) {
    val highs = state.days.map { it?.bodyBatteryHigh?.toFloat() }
    if (highs.all { it == null }) {
        NoData()
        return
    }
    SectionLabel(stringResource(R.string.battery_chart))
    DayLine(state, highs) { it.roundToInt().toString() }
    val day = state.dayOf(state.selected)
    val high = day?.bodyBatteryHigh ?: return
    val low = day.bodyBatteryLow
    val color = MaterialTheme.metricColors.battery
    PulseCard(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(verticalAlignment = androidx.compose.ui.Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text((day.bodyBatteryLatest ?: high).toString(), style = MaterialTheme.typography.displaySmall)
                Text(stringResource(if (day.bodyBatteryLatest != null) R.string.battery_latest else R.string.battery_highest), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(bottom = 6.dp))
            }
            Box(Modifier.fillMaxWidth().height(14.dp).background(color.copy(alpha = 0.18f))) {
                androidx.compose.foundation.Canvas(Modifier.fillMaxSize()) {
                    val from = size.width * ((low ?: high) / 100f)
                    val to = size.width * (high / 100f)
                    drawRect(color, androidx.compose.ui.geometry.Offset(from, 0f), androidx.compose.ui.geometry.Size((to - from).coerceAtLeast(3.dp.toPx()), size.height))
                }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("0", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text("100", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            FigureRow(stringResource(R.string.battery_highest), high.toString())
            FigureRow(stringResource(R.string.battery_lowest), low?.toString())
            FigureRow(stringResource(R.string.battery_charged), day.bodyBatteryCharged?.let { "+$it" })
            FigureRow(stringResource(R.string.battery_drained), day.bodyBatteryDrained?.let { "-$it" })
        }
    }
}

/** The headline move and, per factor, a bar that runs left when it made the fitness age younger and right when older. */
@Composable
private fun FitnessAgeChanges(change: FitnessAgeChange) {
    val good = MaterialTheme.metricColors.fitnessAge
    val bad = MaterialTheme.metricColors.stress
    val since = change.from.date?.format(DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).withLocale(appLocale()))
    val delta = change.delta
    SectionLabel(stringResource(R.string.fitness_change_title))
    PulseCard(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(verticalAlignment = androidx.compose.ui.Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                val noticeable = kotlin.math.abs(delta) >= 0.05
                Text(
                    (if (delta > 0) "+" else if (delta < 0) "−" else "") + formatDecimal(kotlin.math.abs(delta), 1),
                    style = MaterialTheme.typography.displaySmall,
                    color = if (!noticeable) MaterialTheme.colorScheme.onSurface else if (delta < 0) good else bad,
                )
                Text(if (since != null) stringResource(R.string.fitness_change_years_since, since) else stringResource(R.string.fitness_change_years_previous), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(bottom = 6.dp))
            }
            Text(
                "${formatDecimal(change.from.fitnessAge, 1)} → ${formatDecimal(change.to.fitnessAge, 1)}",
                style = MaterialTheme.typography.titleSmall,
            )
            val largest = maxOf(change.drivers.maxOfOrNull { kotlin.math.abs(it.effect) } ?: 0.0, kotlin.math.abs(change.other), 0.1)
            change.drivers.forEach { driver -> DriverRow(driver, largest, good, bad) }
            if (kotlin.math.abs(change.other) >= OTHER_SHOWN_YEARS) {
                DriverRow(FitnessDriver(OTHER_KEY, emptyList(), change.other), largest, good, bad)
            }
            if (!change.explainable) {
                Text(stringResource(R.string.fitness_change_unexplained), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            } else if (change.drivers.isEmpty() && kotlin.math.abs(change.other) < OTHER_SHOWN_YEARS) {
                Text(stringResource(R.string.fitness_change_nothing), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

private const val OTHER_KEY = "other"
private const val OTHER_SHOWN_YEARS = 0.15

@Composable
private fun DriverRow(driver: FitnessDriver, largest: Double, good: androidx.compose.ui.graphics.Color, bad: androidx.compose.ui.graphics.Color) {
    val better = driver.effect < 0
    val tint = if (better) good else bad
    val share = (kotlin.math.abs(driver.effect) / largest).toFloat().coerceIn(0.04f, 1f)
    val name = driverName(driver.key)
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(name, style = MaterialTheme.typography.titleSmall)
            Text(
                stringResource(if (better) R.string.fitness_change_improved else R.string.fitness_change_worsened, formatDecimal(kotlin.math.abs(driver.effect), 1)),
                style = MaterialTheme.typography.labelMedium,
                color = tint,
            )
        }
        Row(Modifier.fillMaxWidth().height(10.dp)) {
            Box(Modifier.weight(1f).fillMaxHeight().background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f)), contentAlignment = androidx.compose.ui.Alignment.CenterEnd) {
                if (better) Box(Modifier.fillMaxWidth(share).fillMaxHeight().background(tint))
            }
            Box(Modifier.width(2.dp).fillMaxHeight().background(MaterialTheme.colorScheme.onSurfaceVariant))
            Box(Modifier.weight(1f).fillMaxHeight().background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f))) {
                if (!better) Box(Modifier.fillMaxWidth(share).fillMaxHeight().background(tint))
            }
        }
        driver.changes.filter { it.from != null && it.to != null && it.from != it.to }.forEach { change ->
            Text(
                "${formatFactor(change.key, change.from!!)} → ${formatFactor(change.key, change.to!!)}${fitnessFactorUnit(change.key)}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun driverName(key: String): String = when (key) {
    VIGOROUS -> stringResource(R.string.fitness_factor_vigorous)
    OTHER_KEY -> stringResource(R.string.fitness_factor_other)
    else -> fitnessFactorName(key)?.let { stringResource(it) } ?: stringResource(R.string.fitness_factor_other)
}

/** BMI to one decimal always; minutes, days and heart rate as the whole numbers or tenths Garmin gives. */
@Composable
private fun formatFactor(key: String, value: Double): String = formatDecimal(value, if (key != "bmi" && value % 1.0 == 0.0) 0 else 1)

@Composable
private fun fitnessFactorUnit(key: String): String = when (key) {
    "rhr" -> " " + stringResource(R.string.unit_bpm)
    "vigorousDaysAvg" -> " " + stringResource(R.string.unit_days_week)
    "vigorousMinutesAvg" -> " " + stringResource(R.string.unit_minutes_week)
    else -> ""
}

/** The fitness age at each reading Garmin gave, so a slow drift or a sudden step can be seen at a glance. */
@Composable
private fun FitnessAgeTimeline(history: List<app.pulse.core.model.FitnessAge>) {
    val readings = history.filter { it.date != null }.sortedBy { it.date }
    SectionLabel(stringResource(R.string.fitness_timeline_title))
    PulseCard(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp)) {
            app.pulse.core.designsystem.component.TrendChart(
                values = readings.map { it.fitnessAge.toFloat() },
                xLabels = axisDates(readings.map { it.date!! }),
                yFormat = { formatDecimal(it.toDouble(), 1) },
                color = MaterialTheme.metricColors.fitnessAge,
                selectedIndex = readings.lastIndex,
            )
        }
    }
}
