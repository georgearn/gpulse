package app.pulse.feature.home

import app.pulse.core.designsystem.format.appLocale
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.TextButton
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.pulse.core.model.HeroMode
import app.pulse.core.model.HomeMetric
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

@Composable
fun HomeRoute(
    onOpenWatch: () -> Unit,
    onEdit: () -> Unit,
    onOpenMetric: (HomeMetric) -> Unit,
    onOpenWorkout: ((String) -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val viewModel: HomeViewModel = hiltViewModel()
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    HomeContent(uiState, onOpenWatch, onEdit, onOpenMetric, onOpenWorkout, viewModel::onLogWeight, viewModel::onAddWater, modifier)
}

@Composable
internal fun HomeContent(
    state: HomeUiState,
    onOpenWatch: () -> Unit,
    onEdit: () -> Unit,
    onOpenMetric: (HomeMetric) -> Unit,
    onOpenWorkout: ((String) -> Unit)?,
    onLogWeight: (Double) -> Unit,
    onAddWater: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    when (state) {
        HomeUiState.Loading -> Box(modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            CircularProgressIndicator()
        }
        HomeUiState.Error -> Box(modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text(stringResource(R.string.home_loading_error), style = MaterialTheme.typography.bodyLarge)
        }
        is HomeUiState.Content -> {
            var logging by remember { mutableStateOf<HomeMetric?>(null) }
            LazyColumn(
                modifier = modifier.fillMaxSize(),
                contentPadding = PaddingValues(horizontal = 20.dp, vertical = 16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                item { HomeHeader(state, onOpenWatch, onEdit) }
                item {
                    when (state.heroMode) {
                        HeroMode.Movement -> MovementHero(state.summary)
                    }
                }
                item {
                    MetricTileGrid(
                        summary = state.summary,
                        heroMode = state.heroMode,
                        metrics = state.metrics,
                        onOpenMetric = { metric ->
                            if (metric == HomeMetric.Weight || metric == HomeMetric.Hydration) logging = metric else onOpenMetric(metric)
                        },
                    )
                }
                item { LoadCard(state.week) }
                state.lastWorkout?.let { workout ->
                    item { LastWorkoutCard(workout, onClick = onOpenWorkout?.let { open -> { open(workout.id) } }) }
                }
            }
            logging?.let { metric ->
                LogEntryDialog(
                    metric = metric,
                    onDismiss = { logging = null },
                    onSave = { amount ->
                        if (metric == HomeMetric.Weight) onLogWeight(amount) else onAddWater(amount.toInt())
                        logging = null
                    },
                )
            }
        }
    }
}

@Composable
private fun LogEntryDialog(metric: HomeMetric, onDismiss: () -> Unit, onSave: (Double) -> Unit) {
    val isWeight = metric == HomeMetric.Weight
    var text by remember { mutableStateOf(if (isWeight) "" else DEFAULT_WATER_ML) }
    val amount = text.replace(',', '.').toDoubleOrNull()?.takeIf { it > 0 }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(if (isWeight) R.string.log_weight_title else R.string.log_water_title)) },
        text = {
            OutlinedTextField(
                value = text,
                onValueChange = { text = it },
                label = { Text(stringResource(if (isWeight) R.string.log_weight_label else R.string.log_water_label)) },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                singleLine = true,
            )
        },
        confirmButton = {
            TextButton(onClick = { amount?.let(onSave) }, enabled = amount != null) { Text(stringResource(R.string.log_save)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.log_cancel)) } },
    )
}

private const val DEFAULT_WATER_ML = "250"

@Composable
private fun HomeHeader(state: HomeUiState.Content, onOpenWatch: () -> Unit, onEdit: () -> Unit) {
    val locale = appLocale()
    val date = LocalDate.now().format(DateTimeFormatter.ofLocalizedDate(FormatStyle.FULL).withLocale(locale))
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column {
            Text(date, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(
                text = stringResource(R.string.home_title),
                style = MaterialTheme.typography.headlineLarge,
                fontWeight = FontWeight.ExtraBold,
            )
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        Surface(
            onClick = onOpenWatch,
            shape = MaterialTheme.shapes.extraLarge,
            color = MaterialTheme.colorScheme.surfaceContainerLowest,
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                val watch = state.watch
                val recentlySynced = watch?.lastSyncEpochMillis?.let { System.currentTimeMillis() - it < RECENT_SYNC_MS } == true
                val dot = if (recentlySynced) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline
                Box(Modifier.size(8.dp).background(dot, CircleShape))
                Text(
                    text = when {
                        watch == null -> stringResource(R.string.home_add_watch)
                        watch.batteryPercent != null -> stringResource(R.string.home_watch_status, watch.name, watch.batteryPercent!!)
                        else -> watch.name
                    },
                    style = MaterialTheme.typography.labelLarge,
                )
            }
        }
        IconButton(onClick = onEdit) {
            Icon(Icons.Filled.Edit, contentDescription = stringResource(R.string.home_edit))
        }
        }
    }
}
private const val RECENT_SYNC_MS = 6L * 60L * 60L * 1000L
