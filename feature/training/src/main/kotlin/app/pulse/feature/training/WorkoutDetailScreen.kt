package app.pulse.feature.training

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.pulse.core.designsystem.component.PulseCard
import app.pulse.core.designsystem.component.ScreenHeader
import app.pulse.core.designsystem.component.SectionLabel
import app.pulse.core.designsystem.format.appLocale
import app.pulse.core.designsystem.format.formatClock
import app.pulse.core.designsystem.format.formatDecimal
import app.pulse.core.designsystem.format.formatDistance
import app.pulse.core.designsystem.format.formatDuration
import app.pulse.core.designsystem.format.formatElevation
import app.pulse.core.designsystem.format.formatNumber
import app.pulse.core.designsystem.format.formatPaceWithUnit
import app.pulse.core.designsystem.format.formatSpeed
import app.pulse.core.designsystem.format.icon
import app.pulse.core.designsystem.theme.metricColors
import app.pulse.core.designsystem.format.labelRes
import app.pulse.core.model.Activity
import app.pulse.core.model.ActivitySplit
import app.pulse.core.model.HeartRateZones
import app.pulse.core.model.SportGroup
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import kotlin.math.roundToInt

@Composable
fun WorkoutDetailRoute(onBack: () -> Unit, modifier: Modifier = Modifier) {
    val viewModel: WorkoutDetailViewModel = hiltViewModel()
    val state by viewModel.state.collectAsStateWithLifecycle()
    Column(
        modifier = modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        ScreenHeader(stringResource(R.string.detail_title), onBack = onBack)
        when (val current = state) {
            DetailState.Loading -> Box(Modifier.fillMaxWidth().height(160.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
            DetailState.Missing -> Text(stringResource(R.string.detail_missing), style = MaterialTheme.typography.bodyLarge)
            is DetailState.Ready -> {
                val activity = current.detail.activity
                Header(activity)
                KeyFigures(activity, current.detail.minHeartRate)
                Analysis(assess(activity, current.recent))
                if (activity.heartRateZoneSeconds.isNotEmpty()) Zones(activity.heartRateZoneSeconds, current.zones)
                if (activity.aerobicEffect != null || activity.trainingLoad != null) Effect(activity)
                if (activity.averagePower != null) Power(activity)
                if (activity.bestSplits.isNotEmpty()) BestEfforts(activity)
                val intervals = current.detail.splits.filter { it.durationSeconds > 0 && it.type != "INTERVAL_ACTIVE" }
                if (intervals.isNotEmpty()) Intervals(intervals)
            }
        }
    }
}

@Composable
private fun Header(activity: Activity) {
    val date = activity.startedAt.format(DateTimeFormatter.ofLocalizedDateTime(FormatStyle.LONG, FormatStyle.SHORT).withLocale(appLocale()))
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
        Icon(activity.sport.icon, contentDescription = null)
        Column {
            Text(activity.name.ifBlank { stringResource(activity.sport.labelRes) }, style = MaterialTheme.typography.titleLarge)
            Text(date, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            activity.locationName?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
        }
    }
}

@Composable
private fun KeyFigures(activity: Activity, minHeartRate: Int?) {
    val usesPace = activity.sport == SportGroup.Running || activity.sport == SportGroup.Walking
    PulseCard(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp)) {
            Figure(stringResource(R.string.detail_duration), formatDuration(activity.durationSeconds.toInt()))
            Figure(stringResource(R.string.detail_distance), activity.distanceMeters?.let { formatDistance(it) })
            if (usesPace) {
                Figure(stringResource(R.string.detail_pace), activity.averagePaceSecondsPerKm?.let { formatPaceWithUnit(it) })
            } else {
                Figure(stringResource(R.string.detail_speed), activity.averageSpeed?.let { formatSpeed(it) })
            }
            Figure(stringResource(R.string.detail_avg_hr), activity.averageHeartRate?.let { "$it bpm" })
            Figure(stringResource(R.string.detail_max_hr), activity.maxHeartRate?.let { "$it bpm" })
            Figure(stringResource(R.string.detail_calories), activity.calories?.let { formatNumber(it) })
            Figure(stringResource(R.string.detail_steps), activity.steps?.let { formatNumber(it) })
            Figure(stringResource(R.string.detail_elevation_gain), activity.elevationGain?.takeIf { it > 0 }?.let { formatElevation(it) })
            Figure(stringResource(R.string.detail_elevation_loss), activity.elevationLoss?.takeIf { it > 0 }?.let { formatElevation(it) })
            Figure(stringResource(R.string.detail_strokes), activity.strokes?.let { formatNumber(it) })
            Figure(stringResource(R.string.detail_laps), activity.lapCount?.takeIf { it > 1 }?.toString())
            Figure(stringResource(R.string.detail_body_battery), activity.bodyBatteryChange?.toString())
        }
    }
}

@Composable
private fun Figure(label: String, value: String?) {
    if (value == null) return
    Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, style = MaterialTheme.typography.titleSmall)
    }
}

@Composable
private fun Zones(seconds: List<Double>, zones: HeartRateZones?) {
    val total = seconds.sum().coerceAtLeast(1.0)
    SectionLabel(stringResource(R.string.detail_zones))
    PulseCard(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            seconds.forEachIndexed { index, value ->
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        stringResource(R.string.detail_zone, index + 1) + (zones?.floors?.getOrNull(index)?.let { " · $it+" } ?: ""),
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.weight(0.34f),
                    )
                    Box(Modifier.weight(0.4f).height(8.dp).background(MaterialTheme.colorScheme.surfaceVariant)) {
                        Box(Modifier.fillMaxWidth((value / total).toFloat()).height(8.dp).background(MaterialTheme.colorScheme.primary))
                    }
                    Text(formatClock(value.roundToInt()), style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(0.26f))
                }
            }
        }
    }
}

@Composable
private fun Effect(activity: Activity) {
    SectionLabel(stringResource(R.string.detail_effect))
    PulseCard(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            activity.trainingEffectLabel?.let { Text(it.lowercase().replace('_', ' ').replaceFirstChar { c -> c.uppercase() }, style = MaterialTheme.typography.titleMedium) }
            activity.aerobicEffect?.let { EffectBar(stringResource(R.string.detail_effect_aerobic), it) }
            activity.anaerobicEffect?.let { EffectBar(stringResource(R.string.detail_effect_anaerobic), it) }
            Figure(stringResource(R.string.detail_load), activity.trainingLoad?.let { it.roundToInt().toString() })
        }
    }
}

@Composable
private fun EffectBar(label: String, value: Double) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(label, style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(0.3f))
        Box(Modifier.weight(0.55f).height(8.dp).background(MaterialTheme.colorScheme.surfaceVariant)) {
            Box(Modifier.fillMaxWidth((value / EFFECT_MAX).toFloat().coerceIn(0f, 1f)).height(8.dp).background(MaterialTheme.colorScheme.primary))
        }
        Text(formatDecimal(value, 1), style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(0.15f))
    }
}

private const val EFFECT_MAX = 5.0

@Composable
private fun Power(activity: Activity) {
    SectionLabel(stringResource(R.string.detail_power))
    PulseCard(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp)) {
            Figure(stringResource(R.string.detail_power_avg), activity.averagePower?.let { stringResource(R.string.detail_power_value, it.roundToInt()) })
            Figure(stringResource(R.string.detail_power_max), activity.maxPower?.let { stringResource(R.string.detail_power_value, it.roundToInt()) })
            Figure(stringResource(R.string.detail_power_norm), activity.normalizedPower?.let { stringResource(R.string.detail_power_value, it.roundToInt()) })
        }
    }
}

@Composable
private fun BestEfforts(activity: Activity) {
    SectionLabel(stringResource(R.string.detail_best_efforts))
    PulseCard(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp)) {
            activity.bestSplits.forEach { best ->
                val label = when (best.distanceMeters) {
                    1000 -> R.string.best_1k
                    1609 -> R.string.best_mile
                    else -> R.string.best_5k
                }
                Figure(stringResource(label), formatClock(best.seconds.roundToInt()))
            }
        }
    }
}

@Composable
private fun Intervals(splits: List<ActivitySplit>) {
    SectionLabel(stringResource(R.string.detail_splits))
    PulseCard(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp)) {
            splits.forEach { split ->
                val name = when {
                    split.type.contains("RUN") -> R.string.split_run
                    split.type.contains("WALK") -> R.string.split_walk
                    split.type.contains("REST") || split.type.contains("RECOVERY") -> R.string.split_rest
                    split.type.contains("WARMUP") -> R.string.split_warmup
                    split.type.contains("COOLDOWN") -> R.string.split_cooldown
                    else -> R.string.split_other
                }
                val times = if (split.splitCount > 1) " ×${split.splitCount}" else ""
                Figure(stringResource(name) + times, formatClock(split.durationSeconds.roundToInt()) + (split.distanceMeters.takeIf { it > 0 }?.let { " · " + formatDistance(it) } ?: ""))
            }
        }
    }
}

@Composable
private fun ratingColor(rating: Rating): Color = when (rating) {
    Rating.Good -> MaterialTheme.metricColors.success
    Rating.Ok -> MaterialTheme.metricColors.warning
    Rating.Improve -> MaterialTheme.colorScheme.error
    Rating.Info -> MaterialTheme.colorScheme.outline
}

private fun Rating.labelRes(): Int = when (this) {
    Rating.Good -> R.string.rating_good
    Rating.Ok -> R.string.rating_ok
    Rating.Improve -> R.string.rating_improve
    Rating.Info -> R.string.rating_info
}

/** Each figure with its verdict and a line on what to do about it, so nothing hides behind an info screen. */
@Composable
internal fun Analysis(stats: List<Assessed>) {
    if (stats.isEmpty()) return
    SectionLabel(stringResource(R.string.analysis_title))
    PulseCard(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            val improve = stats.count { it.rating == Rating.Improve }
            val ok = stats.count { it.rating == Rating.Ok }
            val good = stats.count { it.rating == Rating.Good }
            Text(stringResource(R.string.analysis_summary, improve, ok, good), style = MaterialTheme.typography.titleSmall)
            stats.forEach { AssessedRow(it) }
            Text(stringResource(R.string.analysis_footnote), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun AssessedRow(stat: Assessed) {
    val color = ratingColor(stat.rating)
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Box(Modifier.padding(top = 5.dp).size(10.dp).background(color))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(stringResource(statName(stat.kind)), style = MaterialTheme.typography.bodyMedium)
                Text(statValue(stat), style = MaterialTheme.typography.titleSmall)
            }
            Text(
                text = buildAnnotatedString {
                    withStyle(SpanStyle(color = color, fontWeight = FontWeight.Medium)) { append(stringResource(stat.rating.labelRes())) }
                    append("  ·  " + stringResource(statHint(stat)))
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

private fun statName(kind: StatKind): Int = when (kind) {
    StatKind.Cadence -> R.string.detail_cadence
    StatKind.GroundContact -> R.string.detail_contact
    StatKind.VerticalOscillation -> R.string.detail_oscillation
    StatKind.VerticalRatio -> R.string.detail_ratio
    StatKind.StrideLength -> R.string.detail_stride
    StatKind.AerobicEffect -> R.string.analysis_effect
    StatKind.IntensityMix -> R.string.analysis_mix
    StatKind.PaceVsRecent -> R.string.analysis_pace_recent
    StatKind.LoadVsRecent -> R.string.analysis_load_recent
}

@Composable
private fun statValue(stat: Assessed): String = when (stat.kind) {
    StatKind.Cadence -> stringResource(R.string.detail_cadence_value, stat.value.roundToInt())
    StatKind.GroundContact -> stringResource(R.string.detail_contact_value, stat.value.roundToInt())
    StatKind.VerticalOscillation -> stringResource(R.string.detail_oscillation_value, formatDecimal(stat.value, 1))
    StatKind.VerticalRatio -> "${formatDecimal(stat.value, 1)}%"
    StatKind.StrideLength -> stringResource(R.string.detail_stride_value, formatDecimal(stat.value / 100.0, 2))
    StatKind.AerobicEffect -> formatDecimal(stat.value, 1)
    StatKind.IntensityMix -> if (stat.value < 0) stringResource(R.string.analysis_mix_hard, (-stat.value * 100).roundToInt()) else stringResource(R.string.analysis_mix_easy, (stat.value * 100).roundToInt())
    StatKind.PaceVsRecent, StatKind.LoadVsRecent -> (if (stat.value > 0) "+" else "") + "${(stat.value * 100).roundToInt()}%"
}

private fun statHint(stat: Assessed): Int = when (stat.kind) {
    StatKind.Cadence -> when (stat.rating) {
        Rating.Good -> R.string.hint_cadence_good
        Rating.Ok -> R.string.hint_cadence_ok
        else -> R.string.hint_cadence_improve
    }
    StatKind.GroundContact -> when (stat.rating) {
        Rating.Good -> R.string.hint_contact_good
        Rating.Ok -> R.string.hint_contact_ok
        else -> R.string.hint_contact_improve
    }
    StatKind.VerticalOscillation -> when (stat.rating) {
        Rating.Good -> R.string.hint_oscillation_good
        Rating.Ok -> R.string.hint_oscillation_ok
        else -> R.string.hint_oscillation_improve
    }
    StatKind.VerticalRatio -> when (stat.rating) {
        Rating.Good -> R.string.hint_ratio_good
        Rating.Ok -> R.string.hint_ratio_ok
        else -> R.string.hint_ratio_improve
    }
    StatKind.StrideLength -> R.string.hint_stride
    StatKind.AerobicEffect -> when (stat.rating) {
        Rating.Good -> R.string.hint_effect_good
        Rating.Ok -> R.string.hint_effect_ok
        else -> R.string.hint_effect_light
    }
    StatKind.IntensityMix -> when (stat.rating) {
        Rating.Good -> R.string.hint_mix_easy
        Rating.Ok -> R.string.hint_mix_hard
        else -> R.string.hint_mix_mixed
    }
    StatKind.PaceVsRecent -> when (stat.rating) {
        Rating.Good -> R.string.hint_pace_faster
        Rating.Ok -> R.string.hint_pace_same
        else -> R.string.hint_pace_slower
    }
    StatKind.LoadVsRecent -> if (stat.value > 0) R.string.hint_load_heavier else if (stat.value < 0) R.string.hint_load_lighter else R.string.hint_load_same
}
