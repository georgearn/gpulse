package app.pulse.feature.calendar

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle

@Composable
fun CalendarRoute(onOpenWorkout: (String) -> Unit, modifier: Modifier = Modifier) {
    val viewModel: CalendarViewModel = hiltViewModel()
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    CalendarContent(uiState, viewModel, onOpenWorkout, modifier)
}

@Composable
internal fun CalendarContent(
    state: CalendarUiState,
    actions: CalendarActions,
    onOpenWorkout: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        item {
            Text(
                stringResource(R.string.calendar_title),
                style = MaterialTheme.typography.headlineLarge,
                fontWeight = FontWeight.ExtraBold,
            )
        }
        item { ModeChips(state.mode, actions::onModeSelected) }
        item { MonthCard(state, actions) }
        item { DayDetailCard(state, onOpenWorkout) }
    }
}

@Composable
private fun ModeChips(selected: CalendarMode, onSelect: (CalendarMode) -> Unit) {
    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        items(CalendarMode.entries) { mode ->
            FilterChip(
                selected = mode == selected,
                onClick = { onSelect(mode) },
                label = {
                    Text(
                        stringResource(
                            when (mode) {
                                CalendarMode.Steps -> R.string.calendar_mode_steps
                                CalendarMode.Stress -> R.string.calendar_mode_stress
                                CalendarMode.Floors -> R.string.calendar_mode_floors
                            },
                        ),
                    )
                },
            )
        }
    }
}
