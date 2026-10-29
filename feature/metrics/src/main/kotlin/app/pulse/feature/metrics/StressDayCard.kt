package app.pulse.feature.metrics

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import app.pulse.core.designsystem.component.PulseCard
import app.pulse.core.model.StressBand
import app.pulse.core.model.StressDay

private const val MINUTES_PER_DAY = 24 * 60
private const val SCALE_TOP = 100f

/** The original's all-day stress screen: the day's readings as bars, then the time spent in each band. */
@Composable
internal fun StressDayCard(day: StressDay) {
    PulseCard(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Text(
                stringResource(R.string.stress_today),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.ExtraBold,
                modifier = Modifier.semantics { heading() },
            )
            day.average?.let { average ->
                Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(average.toString(), style = MaterialTheme.typography.displaySmall, fontWeight = FontWeight.ExtraBold)
                    Text(
                        stringResource(R.string.stress_average_level, stringResource(StressDay.band(average).label())),
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.padding(bottom = 6.dp),
                    )
                }
            }
            StressTimeline(day)
            StressBand.entries.forEach { band ->
                BandRow(band, day.minutesIn(band), day.measuredMinutes)
            }
        }
    }
}

@Composable
private fun StressTimeline(day: StressDay) {
    val colors = StressBand.entries.associateWith { it.color() }
    val grid = MaterialTheme.colorScheme.outlineVariant
    Canvas(Modifier.fillMaxWidth().height(110.dp)) {
        val barWidth = (size.width * 3f / MINUTES_PER_DAY).coerceAtLeast(2f)
        for (quarter in 1..3) {
            val y = size.height * quarter / 4f
            drawLine(grid, Offset(0f, y), Offset(size.width, y), strokeWidth = 1f)
        }
        day.samples.forEach { sample ->
            val height = size.height * sample.level / SCALE_TOP
            val x = size.width * sample.minuteOfDay / MINUTES_PER_DAY
            drawRoundRect(
                color = colors.getValue(StressDay.band(sample.level)),
                topLeft = Offset(x, size.height - height),
                size = Size(barWidth, height),
                cornerRadius = CornerRadius(barWidth / 2),
            )
        }
    }
}

@Composable
private fun BandRow(band: StressBand, minutes: Int, total: Int) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Box(Modifier.size(12.dp).background(band.color(), MaterialTheme.shapes.extraSmall))
        Text(stringResource(band.label()), style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
        val percent = if (total > 0) minutes * 100 / total else 0
        Text("${minutes / 60}h ${minutes % 60}m · $percent%", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
    }
}

private fun StressDay.minutesIn(band: StressBand): Int = when (band) {
    StressBand.Rest -> restMinutes
    StressBand.Low -> lowMinutes
    StressBand.Medium -> mediumMinutes
    StressBand.High -> highMinutes
}

private fun StressBand.label(): Int = when (this) {
    StressBand.Rest -> R.string.stress_band_rest
    StressBand.Low -> R.string.stress_band_low
    StressBand.Medium -> R.string.stress_band_medium
    StressBand.High -> R.string.stress_band_high
}

@Composable
private fun StressBand.color(): Color = when (this) {
    StressBand.Rest -> MaterialTheme.colorScheme.tertiary
    StressBand.Low -> MaterialTheme.colorScheme.secondary
    StressBand.Medium -> MaterialTheme.colorScheme.primary
    StressBand.High -> MaterialTheme.colorScheme.error
}
