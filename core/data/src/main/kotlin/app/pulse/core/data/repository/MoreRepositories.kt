package app.pulse.core.data.repository

import app.pulse.core.model.ManualWorkoutInput
import app.pulse.core.model.MenuChange
import app.pulse.core.model.MenuPage
import app.pulse.core.model.PhoneNotification
import app.pulse.core.model.MetricTrend
import app.pulse.core.model.PairingState
import app.pulse.core.model.PerformanceSnapshot
import app.pulse.core.model.PersonalRecord
import app.pulse.core.model.NearbyWatch
import app.pulse.core.model.SuggestedWorkout
import app.pulse.core.model.TrendMetric
import app.pulse.core.model.WatchFile
import kotlinx.coroutines.flow.Flow

interface PerformanceRepository {
    /** Null when the watch data on the phone cannot yield these figures (they are computed by Garmin's servers). */
    fun observeSnapshot(): Flow<PerformanceSnapshot?>
}

interface RecordsRepository {
    fun observeRecords(): Flow<List<PersonalRecord>>
}

interface TrendsRepository {
    fun observeTrend(metric: TrendMetric): Flow<MetricTrend>

    /** Today's stress through the day, with the time in each band (what Garmin Connect's stress screen shows). */
    fun observeStressToday(): Flow<app.pulse.core.model.StressDay>

    /** Today's body battery through the day, with the highest, lowest and what it charged and drained. */
    fun observeBodyBatteryToday(): Flow<app.pulse.core.model.BodyBatteryDay>

    /** Today's curves and totals for the detail screens: heart rate, respiration, pulse ox, steps by hour, calories and more. */
    fun observeToday(): Flow<app.pulse.core.model.TodayDetail>
}

/** The watch's own settings menu, read and changed live over the Bluetooth link. */
interface WatchMenuRepository {
    /** Connects to the selected watch; the link stays open until [close]. */
    suspend fun open(): Result<Unit>

    suspend fun page(compositionId: Int?): Result<MenuPage>

    /** True when the watch accepted the change. */
    suspend fun change(compositionId: Int, rowId: Int, change: MenuChange): Result<Boolean>

    /** Starts or stops the watch ringing so it can be found; true when the watch confirmed. */
    suspend fun findWatch(start: Boolean): Result<Boolean>

    /** Whether the watch's own ECG app is enabled: 1 yes, 0 no, null when the watch did not say. */
    suspend fun ecgStatus(): Result<Int?>

    /** Asks the watch to switch its ECG app on: 0 accepted, 1 refused, null when it did not answer. */
    suspend fun enableEcg(): Result<Int?>

    fun close()
}

/** Carries phone notifications to the watch over an always-on link. */
interface WatchNotificationRepository {
    /** True while the live link to the watch is up. */
    val connected: Flow<Boolean>

    /** Shows the notification on the watch; false when the watch cannot be reached right now. */
    suspend fun post(notification: PhoneNotification): Boolean

    suspend fun remove(id: Int)

    /** Holds the live link open, reconnecting when it drops, until the calling coroutine is cancelled. */
    suspend fun keepConnected()

    /** Retry now: Bluetooth came back on, or the watch just connected to the phone. */
    fun nudge()

    /** Bluetooth is going off: end the live link now instead of waiting for a report that may never come. */
    fun bluetoothOff()

    /** The app came to the front or left it: the watch is told, and a link that is down is retried at once. */
    suspend fun appVisible(visible: Boolean)

    /** Whether files the phone has stored are archived on the watch after a sync. */
    fun setArchiveSyncedFiles(enabled: Boolean)
}

interface BodyLogRepository {
    suspend fun logWeight(kg: Double)
    suspend fun addWater(ml: Int)
}

interface ManualWorkoutRepository {
    suspend fun log(input: ManualWorkoutInput)
}

interface WatchFilesRepository {
    val suggestions: List<SuggestedWorkout>
    fun observeFiles(): Flow<List<WatchFile>>
    suspend fun importFile(uri: String): Result<Unit>
    suspend fun sendSuggestion(id: String)
    suspend fun remove(id: String)
}

interface PairingRepository {
    fun observeState(): Flow<PairingState>
    suspend fun startScan()
    suspend fun select(watch: NearbyWatch)
    fun reset()
}

interface BackupRepository {
    suspend fun exportTo(uri: String): Result<Unit>
    suspend fun importFrom(uri: String): Result<Unit>

    /** Reads a Garmin Connect Activities.csv export and returns how many new workouts it added. */
    suspend fun importGarminCsv(uri: String): Result<Int>
}
