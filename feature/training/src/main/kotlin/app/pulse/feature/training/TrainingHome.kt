package app.pulse.feature.training

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import app.pulse.core.designsystem.component.PulseSegmentedTabs

@Composable
fun TrainingRoute(
    onOpenWorkout: (String) -> Unit,
    onLogWorkout: () -> Unit,
    initialTab: Int = 0,
    modifier: Modifier = Modifier,
) {
    var tab by rememberSaveable(initialTab) { mutableIntStateOf(initialTab) }
    Column(modifier = modifier.fillMaxSize()) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, top = 16.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                stringResource(R.string.training_title),
                style = MaterialTheme.typography.headlineLarge,
                fontWeight = FontWeight.ExtraBold,
            )
            FilledTonalButton(onClick = onLogWorkout) {
                Icon(Icons.Filled.Add, contentDescription = null)
                Text(stringResource(R.string.training_log), modifier = Modifier.padding(start = 6.dp))
            }
        }
        PulseSegmentedTabs(
            options = listOf(
                stringResource(R.string.tab_workouts),
                stringResource(R.string.tab_performance),
                stringResource(R.string.tab_records),
            ),
            selectedIndex = tab,
            onSelect = { tab = it },
            modifier = Modifier.padding(horizontal = 20.dp, vertical = 12.dp),
        )
        Spacer(Modifier.height(4.dp))
        when (tab) {
            0 -> WorkoutsTab(onOpenWorkout, Modifier.weight(1f))
            1 -> PerformanceTab(Modifier.weight(1f))
            else -> RecordsTab(Modifier.weight(1f))
        }
    }
}
