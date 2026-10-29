package app.pulse.feature.settings

import android.text.format.DateUtils
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material.icons.filled.Watch
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import app.pulse.core.designsystem.component.PulseCard
import app.pulse.core.designsystem.component.SettingsRow
import app.pulse.core.designsystem.component.SettingsSwitchRow
import app.pulse.core.designsystem.component.WatchAvatar
import app.pulse.core.designsystem.permission.rememberBluetoothPermissionRequest
import app.pulse.core.model.SyncStage
import app.pulse.core.model.WatchStatus
import app.pulse.core.model.WatchSyncStatus

internal fun LazyListScope.watchTab(
    state: SettingsUiState,
    actions: SettingsActions,
    onPairWatch: () -> Unit,
    onOpenWatchFiles: () -> Unit,
    onOpenWatchMenu: () -> Unit,
) {
    item { WatchCard(state.watch, state.syncStatus, actions::onSyncNow) }
    item {
        PulseCard(modifier = Modifier.fillMaxWidth()) {
            if (state.watch != null) {
                SettingsRow(Icons.Filled.Tune, stringResource(R.string.settings_watch_menu), supporting = stringResource(R.string.settings_watch_menu_hint), onClick = onOpenWatchMenu)
            }
            SettingsSwitchRow(
                icon = Icons.Filled.Sync,
                title = stringResource(R.string.settings_auto_sync),
                supporting = stringResource(R.string.settings_auto_sync_hint),
                checked = state.preferences.autoSync,
                onCheckedChange = actions::onAutoSyncChanged,
            )
            SettingsRow(Icons.Filled.Watch, stringResource(R.string.settings_watch_add), onClick = onPairWatch)
            SettingsRow(Icons.Filled.UploadFile, stringResource(R.string.settings_watch_files), onClick = onOpenWatchFiles)
        }
    }
}

@Composable
private fun WatchCard(watch: WatchStatus?, sync: WatchSyncStatus, onSync: () -> Unit) {
    val requestSync = rememberBluetoothPermissionRequest(onSync)
    PulseCard(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(16.dp),
            horizontalArrangement = Arrangement.spacedBy(14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            WatchAvatar(size = AVATAR_SIZE)
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                if (watch == null) {
                    Text(stringResource(R.string.watch_none_title), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.ExtraBold)
                    Text(stringResource(R.string.watch_none_body), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                } else {
                    Text(watch.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.ExtraBold)
                    val lastSync = watch.lastSyncEpochMillis?.let {
                        stringResource(R.string.watch_last_sync, DateUtils.getRelativeTimeSpanString(it, System.currentTimeMillis(), DateUtils.MINUTE_IN_MILLIS))
                    } ?: stringResource(R.string.watch_never_synced)
                    Text(lastSync, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
                    watch.firmware?.let {
                        Text(stringResource(R.string.watch_firmware, it), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    SyncStatusText(sync)
                    Button(onClick = requestSync, enabled = sync !is WatchSyncStatus.Working) {
                        Text(stringResource(R.string.watch_sync_now))
                    }
                }
            }
        }
    }
}

private val AVATAR_SIZE = 112.dp

@Composable
private fun SyncStatusText(sync: WatchSyncStatus) {
    val text = when (sync) {
        WatchSyncStatus.Idle -> return
        is WatchSyncStatus.Working -> when (sync.stage) {
            SyncStage.Connecting -> stringResource(R.string.sync_connecting)
            SyncStage.Handshake -> stringResource(R.string.sync_handshake)
            SyncStage.ListingFiles -> stringResource(R.string.sync_listing)
            SyncStage.Downloading -> stringResource(R.string.sync_downloading, sync.done, sync.total)
        }
        is WatchSyncStatus.Finished -> stringResource(R.string.sync_finished, sync.downloaded, sync.skipped)
        is WatchSyncStatus.Failed -> stringResource(R.string.sync_failed, sync.reason)
    }
    Text(
        text,
        style = MaterialTheme.typography.labelLarge,
        color = if (sync is WatchSyncStatus.Failed) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
    )
}
