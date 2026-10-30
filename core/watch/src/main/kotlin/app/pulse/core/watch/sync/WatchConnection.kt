package app.pulse.core.watch.sync

import android.annotation.SuppressLint
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothProfile
import android.content.Context
import android.util.Log
import app.pulse.core.watch.ble.GattLink
import app.pulse.core.watch.ble.MultiLinkTransport
import app.pulse.core.model.NotificationActionBridge
import app.pulse.core.model.PhoneNotification
import app.pulse.core.watch.notify.GncsNotifier
import app.pulse.core.watch.protocol.DeviceInformation
import app.pulse.core.watch.protocol.GfdiMessages
import app.pulse.core.watch.settings.WatchMenuLink
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import app.pulse.core.model.WeatherBridge
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
@SuppressLint("MissingPermission")
class WatchConnection @Inject constructor(
    @ApplicationContext private val context: Context,
) {
    private val syncLock = Mutex()
    private val mutableState = MutableStateFlow<SyncState>(SyncState.Idle)

    val state: StateFlow<SyncState> = mutableState.asStateFlow()
    val storage = FitStorage(context)

    private val adapter get() = context.getSystemService(BluetoothManager::class.java)?.adapter

    /** Ends the live link at once, for when Bluetooth is switched off and the system will not report the loss itself. */
    fun dropLive() {
        live?.drop?.invoke()
    }

    /** False while the phone's Bluetooth is switched off, when there is nothing to connect to. */
    val bluetoothOn: Boolean get() = adapter?.isEnabled == true

    /** Paired devices that look like Garmin watches. */
    fun bondedWatches(): List<BondedWatch> = adapter?.bondedDevices.orEmpty()
        .filter { looksLikeGarmin(it.name) }
        .map { BondedWatch(it.address, it.name.orEmpty()) }

    private class Live(val session: GfdiSession, val notifier: GncsNotifier, val device: DeviceInformation, val drop: () -> Unit)

    @Volatile
    private var live: Live? = null

    /** The session of the live link while it is being set up or up, so it can be closed when the link ends. */
    @Volatile
    private var liveSession: GfdiSession? = null
    private val liveSyncLock = Mutex()
    private val mutableLive = MutableStateFlow(false)

    // The last figures the watch pushed are kept, so the app shows today's real numbers from the first frame instead of
    // the older ones in the files until the link is up again.
    private val figuresStore = context.getSharedPreferences("live_figures", Context.MODE_PRIVATE)
    private val mutableFigures = MutableStateFlow(loadFigures())
    private var figuresSavedAt = 0L

    private fun loadFigures(): LiveFigures {
        fun value(key: String): Int? = figuresStore.getInt(key, -1).takeIf { it >= 0 }
        Log.d(TAG, "Loading saved live figures: ${figuresStore.all}")
        return LiveFigures(
            steps = value("steps"), stepGoal = value("stepGoal"), floorsClimbed = value("floors"), floorsGoal = value("floorsGoal"),
            totalCalories = value("calories"), stress = value("stress"), bodyBattery = value("battery"),
            intensityWeek = value("intensityWeek"), intensityGoal = value("intensityGoal"),
            updatedAtMillis = figuresStore.getLong("updatedAt", 0),
        )
    }

    private fun sameDay(first: Long, second: Long): Boolean {
        if (first <= 0 || second <= 0) return false
        val zone = java.time.ZoneId.systemDefault()
        return java.time.Instant.ofEpochMilli(first).atZone(zone).toLocalDate() == java.time.Instant.ofEpochMilli(second).atZone(zone).toLocalDate()
    }

    private fun saveFigures(figures: LiveFigures) {
        val now = System.currentTimeMillis()
        if (now - figuresSavedAt < FIGURES_SAVE_GAP_MS) return
        figuresSavedAt = now
        figuresStore.edit()
            .putInt("steps", figures.steps ?: -1).putInt("stepGoal", figures.stepGoal ?: -1)
            .putInt("floors", figures.floorsClimbed ?: -1).putInt("floorsGoal", figures.floorsGoal ?: -1)
            .putInt("calories", figures.totalCalories ?: -1).putInt("stress", figures.stress ?: -1)
            .putInt("battery", figures.bodyBattery ?: -1).putLong("updatedAt", figures.updatedAtMillis)
            .putInt("intensityWeek", figures.intensityWeek ?: -1).putInt("intensityGoal", figures.intensityGoal ?: -1)
            .apply()
    }

    /** Whether files stored on the phone are archived on the watch, so it closes them out and frees its space. */
    @Volatile
    var archiveSyncedFiles: Boolean = true

    /** The latest figures the watch pushed over the live link (empty until it sends some). */
    val liveFigures: StateFlow<LiveFigures> = mutableFigures.asStateFlow()

    // The watch's monitoring files can stay closed for days, and the live channel only says where a figure is now; what was
    // seen today is kept so the day has a curve (and, for body battery, a level on waking).
    private val batterySeries = LiveSeries(context, "live_battery", BATTERY_MIN_GAP_SECONDS, onlyWhenChanged = true, unchangedGapSeconds = BATTERY_KEEP_GAP_SECONDS)
    private val heartRateSeries = LiveSeries(context, "live_heart_rate", HEART_RATE_GAP_SECONDS)
    private val stressSeries = LiveSeries(context, "live_stress", STRESS_GAP_SECONDS)

    // What the live link reported on each day, kept for days whose monitoring file never arrives.
    private val stepLedger = LiveDayLedger(context, "live_day_steps", LiveDayLedger.Kind.Peak)
    private val floorLedger = LiveDayLedger(context, "live_day_floors", LiveDayLedger.Kind.Peak)
    private val calorieLedger = LiveDayLedger(context, "live_day_calories", LiveDayLedger.Kind.Peak)
    private val batteryLedger = LiveDayLedger(context, "live_day_battery", LiveDayLedger.Kind.Peak)
    private val stressLedger = LiveDayLedger(context, "live_day_stress", LiveDayLedger.Kind.Average)
    private val intensityLedger = LiveDayLedger(context, "live_day_intensity_week", LiveDayLedger.Kind.Peak)

    val liveStepsByDay: StateFlow<Map<java.time.LocalDate, Int>> get() = stepLedger.byDay
    val liveFloorsByDay: StateFlow<Map<java.time.LocalDate, Int>> get() = floorLedger.byDay
    val liveCaloriesByDay: StateFlow<Map<java.time.LocalDate, Int>> get() = calorieLedger.byDay
    val liveBatteryPeakByDay: StateFlow<Map<java.time.LocalDate, Int>> get() = batteryLedger.byDay
    val liveStressByDay: StateFlow<Map<java.time.LocalDate, Int>> get() = stressLedger.byDay

    /** The week's intensity minutes as of the end of each day; a day's own minutes are the rise since the day before. */
    val liveIntensityWeekByDay: StateFlow<Map<java.time.LocalDate, Int>> get() = intensityLedger.byDay

    /** Readings (seconds since 1970, value) the watch pushed today, oldest first. */
    val liveBatterySamples: List<Pair<Long, Int>> get() = batterySeries.samples
    val liveHeartRateSamples: List<Pair<Long, Int>> get() = heartRateSeries.samples
    val liveStressSamples: List<Pair<Long, Int>> get() = stressSeries.samples

    /** True while the always-on link to the watch is up. */
    val liveConnected: StateFlow<Boolean> = mutableLive.asStateFlow()

    /**
     * Keeps one connection to the watch open until it drops, so notifications can reach it within seconds.
     * Sync and the settings menu reuse this link while it is up. Returns when the link is lost or cancelled.
     */
    suspend fun runLive(address: String, forceAutoConnect: Boolean = false): LinkEnd {
        // A sync or menu session that opened its own connection holds the lock; the live link waits its turn instead of
        // being refused and retried in a tight loop (which also tripped the loop's spin guard and delayed the reconnect).
        syncLock.lock()
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        var link: GattLink? = null
        var direct = false
        var up = false
        var end = LinkEnd.Reason.OTHER
        var status = -1
        try {
            val manager = context.getSystemService(BluetoothManager::class.java)
            val device = checkNotNull(adapter) { "Bluetooth is not available" }.getRemoteDevice(address)
            // The original's choice: a watch the phone already holds a link to is connected directly; one that is bonded
            // but away is left to the system (autoConnect), which links up the moment the watch advertises. Only a
            // watch that is not bonded is connected directly, and after repeated direct timeouts the system takes over.
            val heldBySystem = manager?.getConnectionState(device, BluetoothProfile.GATT) != BluetoothProfile.STATE_DISCONNECTED
            val bonded = device.bondState == BluetoothDevice.BOND_BONDED
            direct = (heldBySystem || !bonded) && !forceAutoConnect
            Log.d(TAG, "Link attempt: ${if (direct) "direct" else "autoConnect"} (held by system $heldBySystem, bonded $bonded)")
            val gatt = GattLink(context, device)
            link = gatt
            val characteristics = withContext(Dispatchers.IO) { gatt.connect(autoConnect = !direct) }
            val transport = MultiLinkTransport(gatt, scope)
            check(transport.open(characteristics)) { "This watch does not expose the Garmin link service" }
            val session = GfdiSession(transport, storage, scope, adapter?.name ?: "Android", archiveSyncedFiles = { archiveSyncedFiles }) { step, done, total ->
                mutableState.value = SyncState.Working(step, done, total)
            }
            liveSession = session
            val info = session.handshake()
            // The watch asks for music data once and then expects the phone to remember; keep what it asked for.
            val musicStore = context.getSharedPreferences("music_link", Context.MODE_PRIVATE)
            session.musicFlagsChanged = { flags -> musicStore.edit().putInt("flags", flags).apply() }
            // Until it has asked once, assume what it always asked for so far (127: track, playback, volume and name).
            session.resumeMusic(musicStore.getInt("flags", DEFAULT_MUSIC_FLAGS))
            // The watch pushes steps, floors, heart rate and the like as they change; the original app listens to these
            // channels, and the files only carry the data once the watch has closed them.
            val realtime = RealtimeStream(transport, scope)
            scope.launch {
                realtime.figures.collect { figures ->
                    // The stream starts with an empty value; that is not something the watch said.
                    if (figures.updatedAtMillis == 0L) return@collect
                    // A day's figures never carry over: yesterday's saved steps must not fill gaps in today's.
                    val previous = mutableFigures.value.takeIf { sameDay(it.updatedAtMillis, figures.updatedAtMillis) } ?: LiveFigures()
                    val merged = figures.over(previous)
                    figures.bodyBattery?.let { batterySeries.record(it, figures.updatedAtMillis) }
                    figures.heartRate?.let { heartRateSeries.record(it, figures.updatedAtMillis) }
                    figures.stress?.let { stressSeries.record(it, figures.updatedAtMillis) }
                    figures.steps?.let { stepLedger.record(it, figures.updatedAtMillis) }
                    figures.floorsClimbed?.let { floorLedger.record(it, figures.updatedAtMillis) }
                    figures.totalCalories?.let { calorieLedger.record(it, figures.updatedAtMillis) }
                    figures.bodyBattery?.let { batteryLedger.record(it, figures.updatedAtMillis) }
                    figures.stress?.let { stressLedger.record(it, figures.updatedAtMillis) }
                    figures.intensityWeek?.let { intensityLedger.record(it, figures.updatedAtMillis) }
                    mutableFigures.value = merged
                    saveFigures(merged)
                }
            }
            realtime.start()
            val current = Live(session, GncsNotifier(session), info) { gatt.disconnects.trySend(LINK_DEAD) }
            live = current
            // Like the original app, the watch can ask for a sync when it has new data.
            session.syncRequested = { scope.launch { syncOnLiveLink(current) } }
            session.weatherRequested = { latitude, longitude -> scope.launch { pushWeather(session, latitude, longitude) } }
            // The watch may never ask, so the weather is also sent when the link comes up and every half hour.
            scope.launch {
                while (true) {
                    pushWeather(session, null, null)
                    delay(WEATHER_REFRESH_MS)
                }
            }
            up = true
            // The user's answer to a treadmill calibration request goes back over this link.
            NotificationActionBridge.sendDistanceCalibration = { id, meters ->
                runCatching { session.sendDistanceCalibration(id, meters) }.isSuccess
            }
            mutableLive.value = true
            Log.d(TAG, "Live link up")
            // Tells the watch the phone app is active, which is when it decides to ask for notifications.
            session.send(GfdiMessages.systemEvent(HOST_DID_ENTER_FOREGROUND))
            status = gatt.disconnects.receive()
            end = LinkEnd.Reason.DISCONNECTED
            Log.d(TAG, "Live link lost (status $status)")
        } catch (e: TimeoutCancellationException) {
            // A step of connecting took too long (for example a watch still holding a link from a killed app). That is a
            // failed attempt to retry, not the end of the job; it only looks like a cancellation.
            Log.w(TAG, "Live link timed out: ${e.message}")
            end = if (up) LinkEnd.Reason.OTHER else LinkEnd.Reason.CONNECT_TIMEOUT
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "Live link failed", e)
            status = link?.lastDisconnectStatus ?: -1
            // A link that dropped before it was usable; status 133 is retried once straight away.
            if (!up && e.message?.startsWith("Disconnected") == true) end = LinkEnd.Reason.PREMATURE_DISCONNECT
        } finally {
            live = null
            NotificationActionBridge.sendDistanceCalibration = null
            liveSession?.close()
            liveSession = null
            // With the link gone the heart rate is no longer live; the day's other figures stay.
            mutableFigures.value = mutableFigures.value.copy(heartRate = null)
            mutableLive.value = false
            link?.close(bluetoothOn = adapter?.isEnabled == true)
            scope.cancel()
            syncLock.unlock()
        }
        return LinkEnd(end, direct, status)
    }

    /** The position the watch last reported, used when a push is not an answer to a request. */
    @Volatile
    private var lastWatchPosition: Pair<Double, Double>? = null

    private suspend fun pushWeather(session: GfdiSession, latitude: Double?, longitude: Double?) {
        if (latitude != null && longitude != null) lastWatchPosition = latitude to longitude
        val position = lastWatchPosition
        val report = WeatherBridge.provider?.invoke(position?.first, position?.second) ?: return
        try {
            session.sendWeather(report)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "Could not send weather", e)
        }
    }

    /**
     * Tells the watch the app came to the front or left it, as the original does on every change of the app's
     * visibility; the watch uses the foreground event as its cue to ask the phone for sync, music and notifications.
     */
    suspend fun setAppVisible(visible: Boolean) {
        val current = live ?: return
        runCatching { current.session.send(GfdiMessages.systemEvent(if (visible) HOST_DID_ENTER_FOREGROUND else HOST_DID_ENTER_BACKGROUND)) }
            .onFailure { Log.w(TAG, "Could not tell the watch the app visibility", it) }
    }

    /** Shows a phone notification on the watch; false when there is no live link to carry it. */
    suspend fun postNotification(notification: PhoneNotification): Boolean {
        val current = live ?: return false
        return runCatching { current.notifier.post(notification) }
            .onFailure { Log.w(TAG, "Could not forward notification", it) }
            .isSuccess
    }

    suspend fun removeNotification(id: Int) {
        runCatching { live?.notifier?.remove(id) }
    }

    /**
     * Syncs over the live link. Returns false when the link turned out to be dead (the Bluetooth stack restarted and the
     * link never reported it); the link is then torn down so the caller can connect afresh.
     */
    private suspend fun syncOnLiveLink(current: Live): Boolean {
        if (!liveSyncLock.tryLock()) return true
        try {
            mutableState.value = SyncState.Working(SyncStep.Handshake)
            val summary = current.session.synchronize(current.device)
            mutableState.value = SyncState.Finished(summary.downloaded, summary.skipped, summary.device.bluetoothName, summary.device.firmware)
        } catch (e: TimeoutCancellationException) {
            Log.e(TAG, "Sync on live link timed out", e)
            mutableState.value = SyncState.Failed("The watch took too long to answer")
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Sync on live link failed", e)
            if (generateSequence<Throwable>(e) { it.cause }.any { it is android.os.DeadObjectException }) {
                live = null
                current.drop()
                return false
            }
            mutableState.value = SyncState.Failed(e.message ?: e.javaClass.simpleName)
        } finally {
            liveSyncLock.unlock()
        }
        return true
    }

    suspend fun sync(address: String) {
        live?.let {
            if (syncOnLiveLink(it)) return
            // The dead link is closing; wait for it to release the connection, then sync over a fresh one.
            withTimeoutOrNull(DEAD_LINK_WAIT_MS) { syncLock.lock(); syncLock.unlock() }
        }
        if (!syncLock.tryLock()) return
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        var link: GattLink? = null
        try {
            mutableState.value = SyncState.Working(SyncStep.Connecting)
            val device = checkNotNull(adapter) { "Bluetooth is not available" }.getRemoteDevice(address)
            link = GattLink(context, device)
            val characteristics = withContext(Dispatchers.IO) { link.connect() }
            val transport = MultiLinkTransport(link, scope)
            check(transport.open(characteristics)) { "This watch does not expose the Garmin link service" }
            val session = GfdiSession(transport, storage, scope, adapter?.name ?: "Android", archiveSyncedFiles = { archiveSyncedFiles }) { step, done, total ->
                mutableState.value = SyncState.Working(step, done, total)
            }
            val summary = session.run()
            mutableState.value = SyncState.Finished(summary.downloaded, summary.skipped, summary.device.bluetoothName, summary.device.firmware)
        } catch (e: Exception) {
            Log.e(TAG, "Sync failed", e)
            mutableState.value = SyncState.Failed(e.message ?: e.javaClass.simpleName)
        } finally {
            link?.close(bluetoothOn = adapter?.isEnabled == true)
            scope.cancel()
            syncLock.unlock()
        }
    }

    /**
     * Opens a link for browsing the watch's settings menu. The caller must close it; auto sync waits while it is open.
     * Throws when a sync is already running or the watch cannot be reached.
     */
    suspend fun openMenu(address: String): WatchMenuLink {
        live?.let { return WatchMenuLink(it.session) {} }
        check(syncLock.tryLock()) { "The watch is busy syncing" }
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        var link: GattLink? = null
        fun release() {
            link?.closeNow()
            scope.cancel()
            syncLock.unlock()
        }
        try {
            val device = checkNotNull(adapter) { "Bluetooth is not available" }.getRemoteDevice(address)
            val gatt = GattLink(context, device)
            link = gatt
            val characteristics = withContext(Dispatchers.IO) { gatt.connect() }
            val transport = MultiLinkTransport(gatt, scope)
            check(transport.open(characteristics)) { "This watch does not expose the Garmin link service" }
            val session = GfdiSession(transport, storage, scope, adapter?.name ?: "Android") { _, _, _ -> }
            session.handshake()
            var released = false
            return WatchMenuLink(session) {
                if (!released) {
                    released = true
                    release()
                }
            }
        } catch (e: Exception) {
            release()
            throw e
        }
    }

    private fun looksLikeGarmin(name: String?): Boolean =
        name != null && GARMIN_NAME.containsMatchIn(name)

    private companion object {
        const val TAG = "PulseWatch"
        const val HOST_DID_ENTER_FOREGROUND = 6
        const val HOST_DID_ENTER_BACKGROUND = 7
        const val LINK_DEAD = -1
        const val DEFAULT_MUSIC_FLAGS = 127
        const val FIGURES_SAVE_GAP_MS = 10_000L
        const val MILLIS_PER_SECOND = 1_000L
        const val BATTERY_MIN_GAP_SECONDS = 0L
        const val BATTERY_KEEP_GAP_SECONDS = 15 * 60L
        const val HEART_RATE_GAP_SECONDS = 45L
        const val STRESS_GAP_SECONDS = 150L
        const val WEATHER_REFRESH_MS = 30 * 60 * 1000L
        const val DEAD_LINK_WAIT_MS = 10_000L
        val GARMIN_NAME = Regex("garmin|venu|forerunner|fenix|vivo|instinct|epix|enduro|edge|lily|approach|descent|tactix", RegexOption.IGNORE_CASE)
    }
}

data class BondedWatch(val address: String, val name: String)

/** How one attempt at the live link ended, which decides how the original app's reconnect logic goes on. */
data class LinkEnd(val reason: Reason, val direct: Boolean, val status: Int = -1) {
    enum class Reason { BUSY, CONNECT_TIMEOUT, PREMATURE_DISCONNECT, DISCONNECTED, OTHER }
}
