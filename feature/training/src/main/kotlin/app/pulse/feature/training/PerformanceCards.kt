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
import androidx.compose.foundation.layout.size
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
import app.pulse.core.designsystem.component.PulseCard
import app.pulse.core.designsystem.component.StatusPill
import app.pulse.core.designsystem.format.formatDecimal
import app.pulse.core.model.FitnessAgeFactorKind
import app.pulse.core.model.PerformanceSnapshot
import app.pulse.core.model.TrainingStatus
import kotlin.math.abs

@Composable
internal fun EstimatedPill(fromWatch: Boolean = false) {
    StatusPill(
        text = stringResource(if (fromWatch) R.string.badge_from_watch else R.string.badge_estimated),
        containerColor = if (fromWatch) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.tertiaryContainer,
        contentColor = if (fromWatch) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onTertiaryContainer,
    )
}

@Composable
internal fun TrainingStatusCard(snapshot: PerformanceSnapshot) {
    val (titleRes, bodyRes) = when (snapshot.trainingStatus) {
        TrainingStatus.Productive -> R.string.status_productive to R.string.status_productive_body
        TrainingStatus.Maintaining -> R.string.status_maintaining to R.string.status_maintaining_body
        TrainingStatus.Recovery -> R.string.status_recovery to R.string.status_recovery_body
        TrainingStatus.Unproductive -> R.string.status_unproductive to R.string.status_unproductive_body
        TrainingStatus.Overreaching -> R.string.status_overreaching to R.string.status_overreaching_body
    }
    PulseCard(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.status_label).uppercase(), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                EstimatedPill()
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Box(Modifier.size(14.dp).background(MaterialTheme.colorScheme.primary, CircleShape))
                Text(stringResource(titleRes), style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.ExtraBold)
            }
            Text(stringResource(bodyRes), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                StatTile(snapshot.weeklyLoad.toString(), stringResource(R.string.status_stat_load), Modifier.weight(1f))
            }
        }
    }
}

@Composable
internal fun StatTile(value: String, label: String, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier
            .background(MaterialTheme.colorScheme.surfaceContainer, MaterialTheme.shapes.medium)
            .padding(horizontal = 12.dp, vertical = 10.dp),
    ) {
        Text(value, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.ExtraBold)
        Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
internal fun FitnessAgeCard(snapshot: PerformanceSnapshot) {
    val delta = snapshot.actualAge - snapshot.fitnessAge
    val deltaText = when {
        delta > 0 -> stringResource(R.string.fitness_age_years_younger, delta)
        delta < 0 -> stringResource(R.string.fitness_age_years_older, abs(delta))
        else -> stringResource(R.string.fitness_age_same)
    }
    PulseCard(
        modifier = Modifier.fillMaxWidth(),
        containerColor = MaterialTheme.colorScheme.primaryContainer,
        contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
    ) {
        Column(modifier = Modifier.padding(22.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.fitness_age_label).uppercase(), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                EstimatedPill()
            }
            Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                Text(snapshot.fitnessAge.toString(), style = MaterialTheme.typography.displayMedium, fontWeight = FontWeight.ExtraBold)
                if (snapshot.actualAge > 0) {
                    Column(modifier = Modifier.padding(bottom = 6.dp)) {
                        Text(deltaText, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.ExtraBold)
                        Text(stringResource(R.string.fitness_age_than_actual, snapshot.actualAge), style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
            snapshot.fitnessAgeFactors.forEach { factor ->
                val (nameRes, value) = when (factor.kind) {
                    FitnessAgeFactorKind.Vo2Max -> R.string.factor_vo2 to formatDecimal(factor.value, 0)
                    FitnessAgeFactorKind.RestingHeartRate -> R.string.factor_resting_hr to stringResource(R.string.factor_value_bpm, formatDecimal(factor.value, 0))
                    FitnessAgeFactorKind.BodyMassIndex -> R.string.factor_bmi to formatDecimal(factor.value, 1)
                    FitnessAgeFactorKind.HardMinutes -> R.string.factor_hard_minutes to stringResource(R.string.factor_value_per_week, formatDecimal(factor.value, 0))
                }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(stringResource(nameRes), style = MaterialTheme.typography.labelLarge, modifier = Modifier.width(110.dp))
                    Box(Modifier.weight(1f).height(8.dp).clip(CircleShape).background(MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.15f))) {
                        Box(Modifier.fillMaxHeight().fillMaxWidth(factor.score).background(MaterialTheme.colorScheme.primary))
                    }
                    Text(value, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.ExtraBold, modifier = Modifier.width(64.dp))
                }
            }
        }
    }
}
