package app.pulse.feature.training

import app.pulse.core.designsystem.format.appLocale
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import android.content.Context
import android.content.Intent
import android.widget.Toast
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.material3.TextButton
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.pulse.core.designsystem.format.displayTitle
import app.pulse.core.designsystem.format.formatClock
import app.pulse.core.designsystem.format.formatDistanceKm
import app.pulse.core.designsystem.format.formatPace
import app.pulse.core.model.WorkoutDetail
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

@Composable
fun WorkoutDetailRoute(onBack: () -> Unit, modifier: Modifier = Modifier) {
    val viewModel: WorkoutDetailViewModel = hiltViewModel()
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var editing by remember { mutableStateOf(false) }
    when (val state = uiState) {
        WorkoutDetailUiState.Loading -> Box(modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            CircularProgressIndicator()
        }
        WorkoutDetailUiState.NotFound -> Column(modifier.fillMaxSize().padding(20.dp)) {
            BackButton(onBack)
            Text(stringResource(R.string.detail_not_found), style = MaterialTheme.typography.bodyLarge)
        }
        is WorkoutDetailUiState.Content -> {
            WorkoutDetailContent(
                state.detail,
                onBack,
                onExport = {
                    scope.launch {
                        val file = viewModel.gpx()
                        if (file == null) Toast.makeText(context, R.string.detail_export_failed, Toast.LENGTH_SHORT).show() else shareGpx(context, file.first, file.second)
                    }
                },
                onEdit = { editing = true },
                modifier = modifier,
            )
            if (editing) {
                EditWorkoutDialog(
                    detail = state.detail,
                    onSave = { edit ->
                        viewModel.save(edit)
                        editing = false
                    },
                    onReset = {
                        viewModel.reset()
                        editing = false
                    },
                    onDelete = {
                        editing = false
                        viewModel.delete(onBack)
                    },
                    onDismiss = { editing = false },
                )
            }
        }
    }
}

/** Hands the GPX file to the phone's share sheet, from a file kept in the cache for just that purpose. */
private suspend fun shareGpx(context: Context, name: String, text: String) {
    val file = withContext(Dispatchers.IO) {
        File(File(context.cacheDir, "exports").apply { mkdirs() }, name).also { it.writeText(text) }
    }
    val uri = FileProvider.getUriForFile(context, context.packageName + ".files", file)
    val send = Intent(Intent.ACTION_SEND)
        .setType("application/gpx+xml")
        .putExtra(Intent.EXTRA_STREAM, uri)
        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    context.startActivity(Intent.createChooser(send, null).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
}

@Composable
private fun BackButton(onBack: () -> Unit) {
    IconButton(onClick = onBack) {
        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.detail_back))
    }
}

@Composable
private fun WorkoutDetailContent(detail: WorkoutDetail, onBack: () -> Unit, onExport: () -> Unit, onEdit: () -> Unit, modifier: Modifier = Modifier) {
    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        item { DetailHeader(detail, onBack, onExport, onEdit) }
        item { EffectCard(detail) }
        if (detail.route.isNotEmpty()) item { RouteCard(detail) }
        item { StatsGrid(detail) }
        if (detail.extraStats.isNotEmpty()) item { MoreDetailsCard(detail.extraStats) }
        if (detail.paceSeries.isNotEmpty() || detail.heartRateSeries.isNotEmpty()) item { ChartsCard(detail) }
        if (detail.altitudeSeries.size >= 2) item { ElevationCard(detail) }
        if (detail.zones.isNotEmpty()) item { ZonesCard(detail) }
        if (detail.laps.isNotEmpty()) item { LapsCard(detail) }
    }
}

@Composable
private fun DetailHeader(detail: WorkoutDetail, onBack: () -> Unit, onExport: () -> Unit, onEdit: () -> Unit) {
    val locale = appLocale()
    val formatter = DateTimeFormatter.ofLocalizedDateTime(FormatStyle.MEDIUM, FormatStyle.SHORT).withLocale(locale)
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        BackButton(onBack)
        Column {
            Text(
                detail.workout.startedAt.format(formatter),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(detail.workout.displayTitle(), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.ExtraBold)
        }
        Spacer(Modifier.weight(1f))
        TextButton(onClick = onEdit) { Text(stringResource(R.string.detail_edit)) }
        if (detail.canExportGpx) TextButton(onClick = onExport) { Text(stringResource(R.string.detail_export_gpx)) }
    }
}

@Composable
internal fun statValue(detail: WorkoutDetail): List<Pair<String, String>> = listOf(
    (detail.workout.distanceMeters?.let { formatDistanceKm(it) } ?: "-") to stringResource(R.string.detail_stat_distance),
    formatClock(detail.workout.durationSeconds) to stringResource(R.string.detail_stat_time),
    (detail.averagePaceSecondsPerKm?.let { formatPace(it) } ?: "-") to stringResource(R.string.detail_stat_pace),
    (detail.averageHeartRate?.toString() ?: "-") to stringResource(R.string.detail_stat_heart_rate),
    stringResource(R.string.detail_ascent_value, detail.ascentMeters) to stringResource(R.string.detail_stat_ascent),
    (detail.calories?.toString() ?: "-") to stringResource(R.string.detail_stat_calories),
)
