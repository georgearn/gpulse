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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import app.pulse.core.designsystem.component.PulseCard
import app.pulse.core.designsystem.component.RouteMap
import app.pulse.core.model.TrainingEffectLabel
import app.pulse.core.model.WorkoutDetail

private const val MAX_EFFECT = 5f

@Composable
internal fun EffectCard(detail: WorkoutDetail, modifier: Modifier = Modifier) {
    val (titleRes, bodyRes) = when (detail.workout.effect) {
        TrainingEffectLabel.Recovery -> R.string.detail_effect_recovery_title to R.string.detail_effect_recovery_body
        TrainingEffectLabel.Maintaining -> R.string.detail_effect_maintaining_title to R.string.detail_effect_maintaining_body
        TrainingEffectLabel.Improving -> R.string.detail_effect_improving_title to R.string.detail_effect_improving_body
        TrainingEffectLabel.HighlyImproving -> R.string.detail_effect_highly_title to R.string.detail_effect_highly_body
    }
    PulseCard(
        modifier = modifier.fillMaxWidth(),
        containerColor = MaterialTheme.colorScheme.primaryContainer,
        contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
    ) {
        Column(modifier = Modifier.padding(22.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Text(
                stringResource(R.string.detail_effect_label).uppercase(),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.primary,
            )
            Text(stringResource(titleRes), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.ExtraBold)
            Text(stringResource(bodyRes), style = MaterialTheme.typography.bodyMedium)
            EffectBar(stringResource(R.string.detail_aerobic), detail.workout.aerobicEffect, MaterialTheme.colorScheme.primary)
            EffectBar(stringResource(R.string.detail_anaerobic), detail.workout.anaerobicEffect, MaterialTheme.colorScheme.tertiary)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                EffectChip(stringResource(R.string.detail_load_delta, detail.workout.load), stringResource(R.string.detail_chip_load), Modifier.weight(1f))
                EffectChip(stringResource(R.string.detail_recovery_hours, detail.recoveryHours), stringResource(R.string.detail_chip_recovery), Modifier.weight(1f))
                EffectChip(stringResource(R.string.detail_percent_delta, detail.loadVersusAveragePercent), stringResource(R.string.detail_chip_vs_average), Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun EffectBar(name: String, value: Double, color: Color) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(name, style = MaterialTheme.typography.labelLarge, modifier = Modifier.width(88.dp))
        Box(
            Modifier
                .weight(1f)
                .height(10.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.15f)),
        ) {
            Box(Modifier.fillMaxHeight().fillMaxWidth((value.toFloat() / MAX_EFFECT).coerceIn(0f, 1f)).background(color))
        }
        Text(value.toString(), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.ExtraBold)
    }
}

@Composable
private fun EffectChip(value: String, label: String, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier
            .background(MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.10f), MaterialTheme.shapes.medium)
            .padding(horizontal = 12.dp, vertical = 10.dp),
    ) {
        Text(value, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.ExtraBold)
        Text(label, style = MaterialTheme.typography.labelSmall)
    }
}

@Composable
internal fun RouteCard(detail: WorkoutDetail) {
    PulseCard(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            RouteMap(detail.route, modifier = Modifier.clip(MaterialTheme.shapes.medium))
            Text(
                stringResource(R.string.detail_route),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.ExtraBold,
                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
            )
        }
    }
}
