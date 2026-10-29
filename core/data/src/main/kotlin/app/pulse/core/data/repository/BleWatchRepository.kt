package app.pulse.core.data.repository

import app.pulse.core.model.SyncStage
import app.pulse.core.model.WatchStatus
import app.pulse.core.model.WatchSyncStatus
import app.pulse.core.watch.sync.SyncState
import app.pulse.core.watch.sync.SyncStep
import app.pulse.core.watch.sync.WatchConnection
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
internal class BleWatchRepository @Inject constructor(
    private val connection: WatchConnection,
    private val selection: WatchSelectionStore,
) : WatchRepository {

    override fun observeStatus(): Flow<WatchStatus?> = selection.selected.map { watch ->
        watch?.let { WatchStatus(it.name, it.firmware, batteryPercent = null, lastSyncEpochMillis = it.lastSyncMillis) }
    }

    override fun observeSync(): Flow<WatchSyncStatus> = connection.state.map { it.toModel() }

    override suspend fun sync() {
        val watch = selection.current() ?: return
        connection.sync(watch.address)
        val result = connection.state.value
        if (result is SyncState.Finished) {
            selection.recordSync(result.watchName, result.firmware, System.currentTimeMillis())
        }
    }

    private fun SyncState.toModel(): WatchSyncStatus = when (this) {
        SyncState.Idle -> WatchSyncStatus.Idle
        is SyncState.Working -> WatchSyncStatus.Working(step.toStage(), done, total)
        is SyncState.Finished -> WatchSyncStatus.Finished(downloaded, skipped)
        is SyncState.Failed -> WatchSyncStatus.Failed(reason)
    }

    private fun SyncStep.toStage(): SyncStage = when (this) {
        SyncStep.Connecting -> SyncStage.Connecting
        SyncStep.Handshake -> SyncStage.Handshake
        SyncStep.ListingFiles -> SyncStage.ListingFiles
        SyncStep.Downloading -> SyncStage.Downloading
    }
}
