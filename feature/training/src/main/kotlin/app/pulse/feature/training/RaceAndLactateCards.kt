package app.pulse.feature.training

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import app.pulse.core.designsystem.component.LineChart
import app.pulse.core.designsystem.component.PulseCard
import app.pulse.core.designsystem.format.formatClock
import app.pulse.core.designsystem.format.formatPace
import app.pulse.core.designsystem.theme.metricColors
import app.pulse.core.model.LactateThreshold
import app.pulse.core.model.RaceDistance
import app.pulse.core.model.RacePrediction
import app.pulse.core.model.Vo2Max
import app.pulse.core.designsystem.R as DesignR

@Composable
internal fun LactateCard(threshold: LactateThreshold) {
    PulseCard(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.lactate_title), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.ExtraBold)
                EstimatedPill(fromWatch = true)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                StatTile(
                    value = threshold.heartRate.toString() + " " + stringResource(DesignR.string.unit_bpm),
                    label = stringResource(R.string.lactate_heart_rate_caption, threshold.percentOfMaxHeartRate),
                    modifier = Modifier.weight(1f),
                )
                StatTile(
                    value = formatPace(threshold.paceSecondsPerKm) + " /km",
                    label = stringResource(R.string.lactate_pace_caption),
                    modifier = Modifier.weight(1f),
                )
            }
            LineChart(
                values = threshold.paceHistory.map { it.toFloat() },
                color = MaterialTheme.metricColors.steps,
                invert = true,
            )
            Text(
                stringResource(R.string.lactate_trend, threshold.secondsFasterThanBefore),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
internal fun RacePredictionsCard(predictions: List<RacePrediction>) {
    PulseCard(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.race_title), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.ExtraBold)
                EstimatedPill()
            }
            predictions.forEach { prediction ->
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                Row(modifier = Modifier.fillMaxWidth().padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(stringResource(prediction.distance.labelRes()), style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                    Column(horizontalAlignment = Alignment.End) {
                        Text(formatClock(prediction.seconds), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.ExtraBold)
                        Text(changeText(prediction.changeSeconds), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.metricColors.success)
                    }
                }
            }
            Text(
                stringResource(R.string.race_note),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 8.dp),
            )
        }
    }
}

private fun RaceDistance.labelRes(): Int = when (this) {
    RaceDistance.FiveK -> R.string.race_5k
    RaceDistance.TenK -> R.string.race_10k
    RaceDistance.HalfMarathon -> R.string.race_half
    RaceDistance.Marathon -> R.string.race_marathon
}

@Composable
private fun changeText(changeSeconds: Int): String = when {
    changeSeconds < 0 -> stringResource(R.string.race_faster, formatClock(-changeSeconds))
    changeSeconds > 0 -> stringResource(R.string.race_slower, formatClock(changeSeconds))
    else -> stringResource(R.string.race_unchanged)
}

@Composable
internal fun Vo2Card(vo2: Vo2Max) {
    PulseCard(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.vo2_title), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.ExtraBold)
                EstimatedPill(fromWatch = true)
            }
            Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(vo2.value.toString(), style = MaterialTheme.typography.displaySmall, fontWeight = FontWeight.ExtraBold)
                Text(stringResource(R.string.vo2_unit), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            LineChart(values = vo2.history, color = MaterialTheme.metricColors.sleep, height = 70.dp)
        }
    }
}

