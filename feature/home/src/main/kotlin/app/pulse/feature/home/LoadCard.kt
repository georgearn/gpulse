package app.pulse.feature.home

import app.pulse.core.designsystem.format.appLocale
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import app.pulse.core.designsystem.component.PulseCard
import app.pulse.core.designsystem.format.displayName
import app.pulse.core.designsystem.format.displayTitle
import app.pulse.core.designsystem.format.icon
import app.pulse.core.designsystem.format.formatDistanceKm
import app.pulse.core.model.WeekSummary
import app.pulse.core.model.Workout
import java.time.LocalDate
import java.time.format.TextStyle

private val BarMaxHeight = 72.dp
private val BarMinHeight = 6.dp

@Composable
internal fun LoadCard(week: WeekSummary, modifier: Modifier = Modifier) {
    val locale = appLocale()
    val maxLoad = (week.loadByDay.maxOrNull() ?: 1).coerceAtLeast(1)
    PulseCard(modifier = modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Text(
                stringResource(R.string.load_title),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.ExtraBold,
            )
            Row(
                modifier = Modifier.fillMaxWidth().height(BarMaxHeight + 22.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Bottom,
            ) {
                week.loadByDay.forEachIndexed { index, load ->
                    val barColor = when {
                        index == week.todayIndex -> MaterialTheme.colorScheme.primary
                        load == 0 -> MaterialTheme.colorScheme.surfaceVariant
                        else -> MaterialTheme.colorScheme.primaryContainer
                    }
                    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Box(
                            Modifier
                                .width(22.dp)
                                .height((BarMaxHeight * (load / maxLoad.toFloat())).coerceAtLeast(BarMinHeight))
                                .background(barColor, MaterialTheme.shapes.extraSmall),
                        )
                        Text(
                            LocalDate.now().minusDays((week.loadByDay.size - 1 - index).toLong()).dayOfWeek
                                .getDisplayName(TextStyle.NARROW, locale),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
            Text(
                stringResource(R.string.load_summary),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
internal fun LastWorkoutCard(workout: Workout, onClick: (() -> Unit)?, modifier: Modifier = Modifier) {
    PulseCard(modifier = modifier.fillMaxWidth(), onClick = onClick) {
        Row(
            modifier = Modifier.padding(18.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Box(
                Modifier.size(48.dp).background(MaterialTheme.colorScheme.primaryContainer, MaterialTheme.shapes.medium),
                contentAlignment = Alignment.Center,
            ) {
                Icon(workout.type.icon, contentDescription = null, tint = MaterialTheme.colorScheme.onPrimaryContainer)
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    stringResource(R.string.last_workout_label).uppercase(),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                val distance = workout.distanceMeters?.let { ", " + formatDistanceKm(it) }.orEmpty()
                Text(workout.displayTitle() + distance, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.ExtraBold)
                Text(workout.effect.displayName(), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
            }
            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null, tint = MaterialTheme.colorScheme.outline)
        }
    }
}
