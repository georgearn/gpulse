package app.pulse.feature.settings

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.FileDownload
import androidx.compose.material.icons.outlined.FileUpload
import androidx.compose.material.icons.outlined.History
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import app.pulse.core.designsystem.component.SettingsGroup
import app.pulse.core.designsystem.component.SettingsRow

@Composable
internal fun BackupGroup(status: BackupStatus?, actions: SettingsActions) {
    val exporter = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/zip")) { uri ->
        uri?.let { actions.onBackupExport(it.toString()) }
    }
    val importer = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri?.let { actions.onBackupImport(it.toString()) }
    }
    val csvImporter = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri?.let { actions.onGarminCsvImport(it.toString()) }
    }
    val fileName = stringResource(R.string.settings_backup_file_name)
    SettingsGroup(stringResource(R.string.settings_group_backup)) {
        SettingsRow(
            icon = Icons.Outlined.History,
            title = stringResource(R.string.settings_csv_import),
            supporting = stringResource(R.string.settings_csv_import_hint),
            onClick = { csvImporter.launch(arrayOf("text/csv", "text/comma-separated-values", "application/csv", "text/plain", "application/octet-stream", "application/zip")) },
        )
        SettingsRow(
            icon = Icons.Outlined.FileUpload,
            title = stringResource(R.string.settings_backup_export),
            supporting = stringResource(R.string.settings_backup_export_hint),
            onClick = { exporter.launch(fileName) },
        )
        SettingsRow(
            icon = Icons.Outlined.FileDownload,
            title = stringResource(R.string.settings_backup_import),
            supporting = stringResource(R.string.settings_backup_import_hint),
            onClick = { importer.launch(arrayOf("application/zip", "application/octet-stream")) },
        )
        status?.let { result ->
            Text(
                text = stringResource(
                    when (result) {
                        BackupStatus.Exported -> R.string.settings_backup_exported
                        BackupStatus.Imported -> R.string.settings_backup_imported
                        BackupStatus.CsvImported -> R.string.settings_csv_imported
                        BackupStatus.Failed -> R.string.settings_backup_failed
                    },
                ),
                style = MaterialTheme.typography.labelLarge,
                color = if (result == BackupStatus.Failed) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
            )
        }
    }
}
