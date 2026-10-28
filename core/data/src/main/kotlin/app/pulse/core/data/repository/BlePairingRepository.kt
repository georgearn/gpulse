package app.pulse.core.data.repository

import app.pulse.core.model.NearbyWatch
import app.pulse.core.model.PairingStage
import app.pulse.core.model.PairingState
import app.pulse.core.watch.ble.WatchScanner
import app.pulse.core.watch.sync.WatchConnection
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
internal class BlePairingRepository @Inject constructor(
    private val scanner: WatchScanner,
    private val connection: WatchConnection,
    private val selection: WatchSelectionStore,
) : PairingRepository {

    private val state = MutableStateFlow(PairingState())

    override fun observeState(): Flow<PairingState> = state

    override suspend fun startScan() {
        val bonded = connection.bondedWatches().map { NearbyWatch(it.address, it.name, alreadyPaired = true) }
        state.value = PairingState(stage = PairingStage.Scanning, nearby = bonded)
        scanner.scan().collect { found ->
            state.update { current ->
                if (current.nearby.any { it.id == found.address }) current
                else current.copy(nearby = current.nearby + NearbyWatch(found.address, found.name, alreadyPaired = false))
            }
        }
    }

    override suspend fun select(watch: NearbyWatch) {
        state.update { it.copy(stage = PairingStage.Bonding, selected = watch, error = null) }
        if (scanner.bond(watch.id)) {
            selection.select(watch.id, watch.name)
            state.update { it.copy(stage = PairingStage.Connected) }
        } else {
            state.update { it.copy(stage = PairingStage.Failed, error = "Pairing did not complete") }
        }
    }

    override fun reset() {
        state.value = PairingState()
    }
}
