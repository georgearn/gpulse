package app.pulse.core.watch.sync

sealed interface SyncState {
    data object Idle : SyncState

    data class Working(val step: SyncStep, val done: Int = 0, val total: Int = 0) : SyncState

    data class Finished(val downloaded: Int, val skipped: Int, val watchName: String, val firmware: String) : SyncState

    data class Failed(val reason: String) : SyncState
}

enum class SyncStep { Connecting, Handshake, ListingFiles, Downloading }
