package app.pulse.feature.metrics

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import app.pulse.core.designsystem.component.PulseCard
import app.pulse.core.model.BatteryLevel
import app.pulse.core.model.BodyBatteryDay

private const val MINUTES_PER_DAY = 24 * 60

/** The original's Body Battery screen: the level now and its label, the day's curve, high and low, charged and drained. */
@Composable
internal fun BodyBatteryDayCard(day: BodyBatteryDay) {
    PulseCard(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Text(
                stringResource(R.string.battery_today),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.ExtraBold,
                modifier = Modifier.semantics { heading() },
            )
            day.current?.let { current ->
                Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(current.toString(), style = MaterialTheme.typography.displaySmall, fontWeight = FontWeight.ExtraBold)
                    Text(
                        stringResource(BodyBatteryDay.levelOf(current).label()),
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.padding(bottom = 6.dp),
                    )
                }
            }
            BatteryCurve(day)
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Figure(stringResource(R.string.battery_high), day.high?.toString().orEmpty(), Modifier.weight(1f))
                Figure(stringResource(R.string.battery_low), day.low?.toString().orEmpty(), Modifier.weight(1f))
                Figure(stringResource(R.string.battery_charged), "+${day.charged}", Modifier.weight(1f))
                Figure(stringResource(R.string.battery_drained), "-${day.drained}", Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun BatteryCurve(day: BodyBatteryDay) {
    val line = MaterialTheme.colorScheme.primary
    val fill = Brush.verticalGradient(listOf(line.copy(alpha = 0.30f), line.copy(alpha = 0f)))
    val grid = MaterialTheme.colorScheme.outlineVariant
    Canvas(Modifier.fillMaxWidth().height(120.dp)) {
        for (quarter in 1..3) {
            val y = size.height * quarter / 4f
            drawLine(grid, Offset(0f, y), Offset(size.width, y), strokeWidth = 1f)
        }
        if (day.samples.size < 2) return@Canvas
        fun x(minute: Int) = size.width * minute / MINUTES_PER_DAY
        fun y(level: Int) = size.height * (1f - level / 100f)
        val path = Path().apply {
            moveTo(x(day.samples.first().minuteOfDay), y(day.samples.first().level))
            day.samples.drop(1).forEach { lineTo(x(it.minuteOfDay), y(it.level)) }
        }
        val area = Path().apply {
            addPath(path)
            lineTo(x(day.samples.last().minuteOfDay), size.height)
            lineTo(x(day.samples.first().minuteOfDay), size.height)
            close()
        }
        drawPath(area, fill)
        drawPath(path, line, style = Stroke(3.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
    }
}

@Composable
private fun Figure(label: String, value: String, modifier: Modifier = Modifier) {
    Column(modifier = modifier) {
        Text(value, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.ExtraBold)
        Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

private fun BatteryLevel.label(): Int = when (this) {
    BatteryLevel.VeryLow -> R.string.battery_level_very_low
    BatteryLevel.Low -> R.string.battery_level_low
    BatteryLevel.Medium -> R.string.battery_level_medium
    BatteryLevel.High -> R.string.battery_level_high
}
