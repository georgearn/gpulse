package app.pulse.feature.training

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import app.pulse.core.designsystem.component.PulseCard
import app.pulse.core.designsystem.format.formatHoursMinutes
import app.pulse.core.designsystem.theme.metricColors
import app.pulse.core.model.LoadBucket
import app.pulse.core.model.LoadStatus
import app.pulse.core.model.WeekSummary

private const val BAR_SCALE_MAX = 320f

@Composable
internal fun WeekSummaryCard(week: WeekSummary, modifier: Modifier = Modifier) {
    PulseCard(modifier = modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Stat(formatHoursMinutes(week.activeSeconds), stringResource(R.string.training_active_time))
                Stat(week.load.toString(), stringResource(R.string.training_load))
                Stat(week.workoutCount.toString(), stringResource(R.string.training_workouts))
            }
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                LoadBar(stringResource(R.string.load_low_aerobic), week.lowAerobic)
                LoadBar(stringResource(R.string.load_high_aerobic), week.highAerobic)
                LoadBar(stringResource(R.string.load_anaerobic), week.anaerobic)
            }
            Text(
                text = stringResource(R.string.balance_label) + " " + stringResource(balanceMessage(week)),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier
                    .fillMaxWidth()
                    .background(MaterialTheme.colorScheme.surfaceContainer, MaterialTheme.shapes.medium)
                    .padding(12.dp),
            )
        }
    }
}

private fun balanceMessage(week: WeekSummary): Int = when {
    week.anaerobic.status == LoadStatus.Low -> R.string.balance_low_anaerobic
    week.lowAerobic.status == LoadStatus.Low || week.highAerobic.status == LoadStatus.Low -> R.string.balance_low_aerobic
    week.lowAerobic.status == LoadStatus.High || week.highAerobic.status == LoadStatus.High ||
        week.anaerobic.status == LoadStatus.High -> R.string.balance_high
    else -> R.string.balance_ok
}

@Composable
private fun Stat(value: String, label: String) {
    Column {
        Text(value, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.ExtraBold)
        Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun LoadBar(name: String, bucket: LoadBucket) {
    val colors = MaterialTheme.metricColors
    val (statusColor, statusText) = when (bucket.status) {
        LoadStatus.OnTarget -> colors.success to stringResource(R.string.status_on_target)
        LoadStatus.Low -> colors.warning to stringResource(R.string.status_low)
        LoadStatus.High -> colors.warning to stringResource(R.string.status_high)
    }
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(name, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
            Text(statusText, style = MaterialTheme.typography.labelLarge, color = statusColor)
        }
        Box(
            Modifier
                .fillMaxWidth()
                .height(10.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.surfaceVariant),
        ) {
            Segment(start = bucket.targetMin / BAR_SCALE_MAX, end = bucket.targetMax / BAR_SCALE_MAX, color = MaterialTheme.colorScheme.primaryContainer)
            Segment(start = 0f, end = bucket.value / BAR_SCALE_MAX, color = statusColor)
        }
    }
}

@Composable
private fun Segment(start: Float, end: Float, color: Color) {
    Canvas(Modifier.fillMaxSize()) {
        val from = size.width * start.coerceIn(0f, 1f)
        val to = size.width * end.coerceIn(0f, 1f)
        drawRect(color, topLeft = Offset(from, 0f), size = Size((to - from).coerceAtLeast(0f), size.height))
    }
}
