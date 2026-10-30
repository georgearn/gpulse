package app.pulse.core.data.repository

import android.util.Log
import app.pulse.core.model.NotificationActionBridge
import app.pulse.core.model.PhoneNotification
import app.pulse.core.watch.sync.LinkEnd
import app.pulse.core.watch.sync.WatchConnection
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import java.time.LocalDate
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.random.Random

@Singleton
internal class BleWatchNotificationRepository @Inject constructor(
    private val connection: WatchConnection,
    private val selection: WatchSelectionStore,
    private val fitness: ImportedFitnessStore,
) : WatchNotificationRepository {

    private val nudges = Channel<Unit>(Channel.CONFLATED)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    init {
        // The watch works out fitness age and VO2 max itself and tells the phone when they change (the original app only
        // shows a notification and fetches the figures from Garmin's servers, which this app does not use).
        NotificationActionBridge.watchAlert = { type, data -> scope.launch { keepWatchFigure(type, data) } }
    }

    /** Keeps the number that came with a fitness age or VO2 max alert, when it looks like such a figure; anything else is only logged. */
    private suspend fun keepWatchFigure(type: Int, data: Int) {
        when {
            type == ALERT_FITNESS_AGE && data in FITNESS_AGE_RANGE -> fitness.update { profile ->
                val today = LocalDate.now().toString()
                profile.copy(fitnessAge = (profile.fitnessAge.filterNot { it.date == today } + RestingHeartRatePoint(today, data)).sortedBy { it.date })
            }
            type == ALERT_VO2_MAX && data in VO2_MAX_RANGE -> fitness.update { it.copy(vo2Max = data.toDouble()) }
            type == ALERT_FITNESS_AGE || type == ALERT_VO2_MAX -> Log.d(TAG, "Watch alert $type has a number that is not a plain figure: $data")
        }
    }

    override val connected: Flow<Boolean> = connection.liveConnected

    override suspend fun post(notification: PhoneNotification): Boolean = connection.postNotification(notification)

    override suspend fun remove(id: Int) = connection.removeNotification(id)

    override fun nudge() {
        nudges.trySend(Unit)
    }

    override fun bluetoothOff() = connection.dropLive()

    override fun setArchiveSyncedFiles(enabled: Boolean) {
        connection.archiveSyncedFiles = enabled
    }

    override suspend fun appVisible(visible: Boolean) {
        if (visible) nudge()
        connection.setAppVisible(visible)
    }

    /**
     * The original app's reconnect rules (its BleConnection and SingleShotConnection classes), kept as they are:
     * - every attempt that ends is followed by a new one after 450 ms plus up to 250 ms of jitter, with no growing pause;
     * - a watch the phone is bonded to but not connected to is left to the system (autoConnect), which waits for it;
     * - three direct attempts in a row that time out switch to autoConnect;
     * - an attempt that dropped with status 133 is repeated after the same short pause (the original does it once);
     * - if the pairing is gone, nothing is tried until the user pairs again, and while Bluetooth is off nothing is
     *   tried until [nudge] reports it is back on (or the watch's link comes up).
     */
    override suspend fun keepConnected() {
        var directTimeouts = 0
        var quickFailures = 0
        while (true) {
            if (!connection.bluetoothOn) {
                Log.d(TAG, "Link loop: Bluetooth is off, waiting")
                nudges.receive()
                directTimeouts = 0
                continue
            }
            val watch = selection.current()
            if (watch == null || connection.bondedWatches().none { it.address == watch.address }) {
                Log.d(TAG, "Link loop: ${if (watch == null) "no watch selected" else "watch is not paired"}, waiting")
                withTimeoutOrNull(IDLE_CHECK_MS) { nudges.receive() }
                continue
            }
            val startedAt = System.currentTimeMillis()
            val end = try {
                connection.runLive(watch.address, forceAutoConnect = directTimeouts >= DIRECT_TIMEOUT_LIMIT)
            } catch (e: kotlinx.coroutines.TimeoutCancellationException) {
                // Never let one slow attempt end the loop: the next one starts after the pause below.
                LinkEnd(LinkEnd.Reason.OTHER, direct = false)
            }
            val lasted = System.currentTimeMillis() - startedAt
            Log.d(TAG, "Link loop: attempt ended ${end.reason} (direct ${end.direct}, status ${end.status}) after ${lasted / 1000}s")
            directTimeouts = if (end.reason == LinkEnd.Reason.CONNECT_TIMEOUT && end.direct) directTimeouts + 1 else 0
            if (directTimeouts >= DIRECT_TIMEOUT_LIMIT) Log.d(TAG, "Link loop: too many direct timeouts, using autoConnect")
            // Not in the original, which runs where nothing else can go wrong this fast: a loop of attempts that all
            // fail within moments backs off instead of spinning.
            quickFailures = if (lasted < QUICK_FAILURE_MS && end.reason != LinkEnd.Reason.DISCONNECTED) quickFailures + 1 else 0
            val pause = if (quickFailures >= QUICK_FAILURE_LIMIT) SPIN_GUARD_MS else RETRY_BASE_MS + Random.nextLong(JITTER_MS)
            val woken = withTimeoutOrNull(pause) { nudges.receive() }
            if (woken != null) quickFailures = 0
        }
    }

    private companion object {
        const val TAG = "PulseWatch"
        const val ALERT_FITNESS_AGE = 13
        const val ALERT_VO2_MAX = 14
        val FITNESS_AGE_RANGE = 14..95
        val VO2_MAX_RANGE = 10..90
        const val RETRY_BASE_MS = 450L
        const val JITTER_MS = 250L
        const val DIRECT_TIMEOUT_LIMIT = 3
        const val IDLE_CHECK_MS = 60_000L
        const val QUICK_FAILURE_MS = 2_000L
        const val QUICK_FAILURE_LIMIT = 8
        const val SPIN_GUARD_MS = 30_000L
    }
}
