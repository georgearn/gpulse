package app.pulse.feature.device

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.pulse.core.designsystem.component.PulseCard
import app.pulse.core.designsystem.component.SectionLabel
import app.pulse.core.model.WatchFile
import app.pulse.core.model.WatchFileKind

@Composable
fun WatchFilesRoute(onBack: () -> Unit, modifier: Modifier = Modifier) {
    val viewModel: WatchFilesViewModel = hiltViewModel()
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri?.let { viewModel.onFilePicked(it.toString()) }
    }
    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.device_back))
                }
                Text(stringResource(R.string.files_title), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.ExtraBold)
            }
        }
        item {
            PulseCard(
                modifier = Modifier.fillMaxWidth(),
                containerColor = MaterialTheme.colorScheme.primaryContainer,
                contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
            ) {
                Column(modifier = Modifier.padding(22.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(stringResource(R.string.files_add_title), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.ExtraBold)
                    Text(stringResource(R.string.files_add_body), style = MaterialTheme.typography.bodyMedium)
                    Button(onClick = { picker.launch(arrayOf("*/*")) }) { Text(stringResource(R.string.files_choose)) }
                    if (state.importFailed) {
                        Text(stringResource(R.string.files_import_failed), color = MaterialTheme.colorScheme.error)
                    }
                }
            }
        }
        item { SectionLabel(stringResource(R.string.files_queued)) }
        if (state.files.isEmpty()) item { Text(stringResource(R.string.files_empty), style = MaterialTheme.typography.bodyMedium) }
        else item {
            PulseCard(modifier = Modifier.fillMaxWidth()) {
                state.files.forEachIndexed { index, file ->
                    if (index > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    QueuedFileRow(file, onRemove = { viewModel.onRemove(file.id) })
                }
            }
        }
        item { SectionLabel(stringResource(R.string.files_suggested)) }
        item { Text(stringResource(R.string.files_suggested_hint), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant) }
        item {
            PulseCard(modifier = Modifier.fillMaxWidth()) {
                state.suggestions.forEachIndexed { index, suggestion ->
                    if (index > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    Row(modifier = Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(stringResource(suggestionTitleRes(suggestion.id)), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                            Text(stringResource(suggestionBodyRes(suggestion.id)), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        FilledTonalButton(onClick = { viewModel.onSendSuggestion(suggestion.id) }) { Text(stringResource(R.string.files_send)) }
                    }
                }
            }
        }
    }
}

@Composable
private fun QueuedFileRow(file: WatchFile, onRemove: () -> Unit) {
    val kind = stringResource(if (file.kind == WatchFileKind.Course) R.string.files_kind_course else R.string.files_kind_workout)
    Row(modifier = Modifier.fillMaxWidth().padding(start = 16.dp, top = 8.dp, bottom = 8.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(modifier = Modifier.weight(1f)) {
            Text(file.name, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
            Text(
                stringResource(R.string.files_meta, kind, file.format, ((file.sizeBytes + KB - 1) / KB).toString()),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        TextButton(onClick = onRemove) { Text(stringResource(R.string.files_remove), color = MaterialTheme.colorScheme.error) }
    }
}

private const val KB = 1024L
