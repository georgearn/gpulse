package app.pulse.core.model

data class WatchStatus(
    val name: String,
    val firmware: String?,
    val batteryPercent: Int?,
    val lastSyncEpochMillis: Long?,
)

enum class SyncStage { Connecting, Handshake, ListingFiles, Downloading }

sealed interface WatchSyncStatus {
    data object Idle : WatchSyncStatus

    data class Working(val stage: SyncStage, val done: Int, val total: Int) : WatchSyncStatus

    data class Finished(val downloaded: Int, val skipped: Int) : WatchSyncStatus

    data class Failed(val reason: String) : WatchSyncStatus
}
