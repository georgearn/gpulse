package app.pulse.feature.training

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import app.pulse.core.designsystem.component.LineChart
import app.pulse.core.designsystem.component.PulseCard
import app.pulse.core.designsystem.format.formatClock
import app.pulse.core.designsystem.format.formatPace
import app.pulse.core.designsystem.theme.metricColors
import app.pulse.core.designsystem.format.formatDecimal
import app.pulse.core.model.DetailStat
import app.pulse.core.model.DetailStatKind
import app.pulse.core.model.WorkoutDetail

@Composable
internal fun StatsGrid(detail: WorkoutDetail) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        statValue(detail).chunked(3).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                row.forEach { (value, label) ->
                    PulseCard(modifier = Modifier.weight(1f)) {
                        Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 14.dp)) {
                            Text(value, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.ExtraBold)
                            Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun MoreDetailsCard(stats: List<DetailStat>) {
    PulseCard(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(stringResource(R.string.detail_more_title), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.ExtraBold)
            stats.forEach { stat ->
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(stringResource(stat.kind.labelRes()), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(stat.text(), style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

private fun DetailStatKind.labelRes(): Int = when (this) {
    DetailStatKind.BestPace -> R.string.detail_best_pace
    DetailStatKind.AverageCadence -> R.string.detail_avg_cadence
    DetailStatKind.MaxCadence -> R.string.detail_max_cadence
    DetailStatKind.StrideLength -> R.string.detail_stride
    DetailStatKind.VerticalRatio -> R.string.detail_vertical_ratio
    DetailStatKind.VerticalOscillation -> R.string.detail_vertical_oscillation
    DetailStatKind.GroundContactTime -> R.string.detail_ground_contact
    DetailStatKind.AveragePower -> R.string.detail_avg_power
    DetailStatKind.MaxPower -> R.string.detail_max_power
    DetailStatKind.BodyBatteryDrop -> R.string.detail_body_battery_drop
    DetailStatKind.Descent -> R.string.detail_descent
    DetailStatKind.LapCount -> R.string.detail_lap_count
    DetailStatKind.NormalizedPower -> R.string.detail_normalized_power
    DetailStatKind.AverageTemperature -> R.string.detail_avg_temperature
    DetailStatKind.GradeAdjustedPace -> R.string.detail_grade_adjusted_pace
}

private fun DetailStat.text(): String = when (kind) {
    DetailStatKind.BestPace -> formatPace(value.toInt()) + " /km"
    DetailStatKind.AverageCadence, DetailStatKind.MaxCadence -> value.toInt().toString() + " spm"
    DetailStatKind.StrideLength -> formatDecimal(value, 2) + " m"
    DetailStatKind.VerticalRatio -> formatDecimal(value, 1) + " %"
    DetailStatKind.VerticalOscillation -> formatDecimal(value, 1) + " cm"
    DetailStatKind.GroundContactTime -> value.toInt().toString() + " ms"
    DetailStatKind.AveragePower, DetailStatKind.MaxPower -> value.toInt().toString() + " W"
    DetailStatKind.BodyBatteryDrop -> value.toInt().toString()
    DetailStatKind.Descent -> value.toInt().toString() + " m"
    DetailStatKind.LapCount -> value.toInt().toString()
    DetailStatKind.NormalizedPower -> value.toInt().toString() + " W"
    DetailStatKind.AverageTemperature -> value.toInt().toString() + " °C"
    DetailStatKind.GradeAdjustedPace -> formatPace(value.toInt()) + " /km"
}

@Composable
internal fun ChartsCard(detail: WorkoutDetail) {
    val colors = MaterialTheme.metricColors
    PulseCard(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(stringResource(R.string.detail_pace_chart), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.ExtraBold)
            LineChart(detail.paceSeries.map { it.toFloat() }, color = colors.steps, invert = true, height = 90.dp)
            Text(stringResource(R.string.detail_hr_chart), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.ExtraBold)
            LineChart(detail.heartRateSeries.map { it.toFloat() }, color = colors.heartRate, height = 90.dp)
        }
    }
}

/** Altitude along the workout, the original's elevation profile. */
@Composable
internal fun ElevationCard(detail: WorkoutDetail) {
    PulseCard(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(stringResource(R.string.detail_elevation), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.ExtraBold)
                Text(
                    stringResource(R.string.detail_elevation_range, detail.altitudeSeries.min(), detail.altitudeSeries.max()),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            LineChart(detail.altitudeSeries.map { it.toFloat() }, color = MaterialTheme.metricColors.battery, height = 90.dp)
        }
    }
}

@Composable
internal fun ZonesCard(detail: WorkoutDetail) {
    val total = detail.zones.sumOf { it.seconds }.coerceAtLeast(1)
    PulseCard(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(stringResource(R.string.detail_zones), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.ExtraBold)
            detail.zones.forEach { zone ->
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(stringResource(R.string.detail_zone, zone.zone), style = MaterialTheme.typography.labelMedium, modifier = Modifier.width(56.dp))
                    Box(Modifier.weight(1f).height(12.dp).clip(CircleShape).background(MaterialTheme.colorScheme.surfaceVariant)) {
                        Box(
                            Modifier
                                .fillMaxHeight()
                                .fillMaxWidth(zone.seconds / total.toFloat())
                                .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.35f + 0.13f * zone.zone)),
                        )
                    }
                    Text(formatClock(zone.seconds), style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@Composable
internal fun LapsCard(detail: WorkoutDetail) {
    PulseCard(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(stringResource(R.string.detail_laps), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.ExtraBold)
            detail.laps.forEach { lap ->
                Row(modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                    Text(lap.index.toString(), modifier = Modifier.width(40.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(stringResource(R.string.detail_lap_pace, formatPace(lap.paceSecondsPerKm)), modifier = Modifier.weight(1f), fontWeight = FontWeight.Bold)
                    Text(stringResource(R.string.detail_lap_hr, lap.averageHeartRate), fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}
