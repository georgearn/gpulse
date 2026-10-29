package app.pulse.core.data.library

import app.pulse.core.watch.fit.ActivityDecoder
import app.pulse.core.watch.fit.FitParser
import app.pulse.core.watch.fit.MonitorData
import app.pulse.core.watch.fit.MonitorDecoder
import app.pulse.core.watch.fit.ParsedActivity
import app.pulse.core.watch.sync.SyncState
import app.pulse.core.watch.sync.WatchConnection
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.io.File
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton

/** Totals for one local calendar day, merged from every monitoring file that touches it. */
internal data class DayStats(
    val date: LocalDate,
    val steps: Int,
    val distanceMeters: Double,
    val activeCalories: Int,
    val restingKcalPerDay: Int?,
    val restingHeartRate: Int?,
    val averageStress: Int?,
    val latestStress: Int?,
    val bodyBattery: Int?,
    val bodyBatteryPeak: Int?,
    val respiration: Int? = null,
    val pulseOx: Int? = null,
    val moderateMinutes: Int = 0,
    val vigorousMinutes: Int = 0,
    /** Every stress reading of the day (seconds since 1970, level 0 to 100), oldest first. */
    val stressSamples: List<Pair<Long, Int>> = emptyList(),
    /** Every body battery reading of the day (seconds since 1970, level 0 to 100), oldest first. */
    val batterySamples: List<Pair<Long, Int>> = emptyList(),
    /** Heart rate, respiration and pulse ox readings of the day (seconds since 1970, value), oldest first. */
    val heartRateSamples: List<Pair<Long, Int>> = emptyList(),
    val respirationSamples: List<Pair<Long, Int>> = emptyList(),
    val pulseOxSamples: List<Pair<Long, Int>> = emptyList(),
    /** Steps taken in each hour of the day, 24 values, worked out from the watch's running step counts. */
    val hourlySteps: List<Int> = emptyList(),
) {
    /** Garmin's intensity minutes: vigorous minutes count twice. */
    val intensityMinutes: Int get() = moderateMinutes + 2 * vigorousMinutes
}

/** Everything decoded from the FIT files stored on the phone. */
internal class LibrarySnapshot(
    val days: Map<LocalDate, DayStats>,
    val activities: List<ParsedActivity>,
) {
    companion object {
        val Empty = LibrarySnapshot(emptyMap(), emptyList())
    }
}

internal object DayAggregator {
    private const val RESTING_FRACTION = 0.1
    private const val MIN_RESTING_SAMPLES = 10
    private const val HOURS_PER_DAY = 24

    /**
     * Steps per hour: the watch reports a running count for each kind of movement, so what was taken in an hour is the
     * rise in that count, added over the kinds. A rise between two readings is put in the hour of the later one.
     */
    private fun hourlyStepsOf(date: LocalDate, counts: Map<Pair<LocalDate, Int>, List<Pair<Long, Int>>>, zone: ZoneId): List<Int> {
        val hours = IntArray(HOURS_PER_DAY)
        counts.filterKeys { it.first == date }.values.forEach { series ->
            var previous = 0
            series.sortedBy { it.first }.forEach { (seconds, count) ->
                val rise = count - previous
                val hour = Instant.ofEpochSecond(seconds - 1).atZone(zone).hour
                // The first count we have for the day, if it starts after midnight, holds steps of earlier hours we
                // cannot place, so it only sets the starting point.
                if (rise > 0 && !(previous == 0 && hour > 0)) hours[hour] += rise
                previous = maxOf(previous, count)
            }
        }
        return hours.toList()
    }

    fun aggregate(monitors: List<MonitorData>, zone: ZoneId): Map<LocalDate, DayStats> {
        fun dateOf(epochSeconds: Long): LocalDate = Instant.ofEpochSecond(epochSeconds).atZone(zone).toLocalDate()

        // Counters are cumulative per activity type and reset at midnight, so the daily value is the per-type maximum.
        val stepsPerType = HashMap<Pair<LocalDate, Int>, Int>()
        val distancePerType = HashMap<Pair<LocalDate, Int>, Double>()
        val caloriesPerType = HashMap<Pair<LocalDate, Int>, Int>()
        val heartRates = HashMap<LocalDate, MutableList<Int>>()
        val timedHeartRates = HashMap<LocalDate, MutableList<Pair<Long, Int>>>()
        val stepCounts = HashMap<Pair<LocalDate, Int>, MutableList<Pair<Long, Int>>>()
        val stress =HashMap<LocalDate, MutableList<Pair<Long, Int>>>()
        val battery = HashMap<LocalDate, MutableList<Pair<Long, Int>>>()
        val resting = HashMap<LocalDate, Int>()
        val respiration = HashMap<LocalDate, MutableList<Pair<Long, Int>>>()
        val pulseOx = HashMap<LocalDate, MutableList<Pair<Long, Int>>>()
        val moderate = HashMap<LocalDate, Int>()
        val vigorous = HashMap<LocalDate, Int>()
        val measuredResting = HashMap<LocalDate, Pair<Long, Int>>()

        for (monitor in monitors) {
            // The watch's own resting heart rate; the newest reading of the day wins.
            for (sample in monitor.restingHeartRates) {
                val date = dateOf(sample.epochSeconds)
                val known = measuredResting[date]
                if (known == null || sample.epochSeconds >= known.first) measuredResting[date] = sample.epochSeconds to sample.value
            }
            for (reading in monitor.readings) {
                // A reading is stamped at the end of its interval, and the watch writes the previous day's final totals
                // stamped at exactly midnight. One second back keeps those with the day they belong to; otherwise
                // yesterday's total counted as today's and hid the real steps of the new day.
                val counterDate = dateOf(reading.epochSeconds - 1)
                reading.moderateMinutes?.let { moderate.merge(counterDate, it, ::maxOf) }
                reading.vigorousMinutes?.let { vigorous.merge(counterDate, it, ::maxOf) }
                val key = counterDate to reading.activityType
                reading.steps?.let {
                    stepsPerType.merge(key, it, ::maxOf)
                    stepCounts.getOrPut(key) { ArrayList() } += reading.epochSeconds to it
                }
                reading.distanceMeters?.let { distancePerType.merge(key, it, ::maxOf) }
                reading.activeCalories?.let { caloriesPerType.merge(key, it, ::maxOf) }
            }
            for (sample in monitor.heartRates) {
                val date = dateOf(sample.epochSeconds)
                heartRates.getOrPut(date) { ArrayList() } += sample.bpm
                timedHeartRates.getOrPut(date) { ArrayList() } += sample.epochSeconds to sample.bpm
            }
            for (sample in monitor.stress) {
                val date = dateOf(sample.epochSeconds)
                sample.stress?.let { stress.getOrPut(date) { ArrayList() } += sample.epochSeconds to it }
                sample.bodyBattery?.let { battery.getOrPut(date) { ArrayList() } += sample.epochSeconds to it }
            }
            for (sample in monitor.respiration) respiration.getOrPut(dateOf(sample.epochSeconds)) { ArrayList() } += sample.epochSeconds to sample.value
            for (sample in monitor.pulseOx) pulseOx.getOrPut(dateOf(sample.epochSeconds)) { ArrayList() } += sample.epochSeconds to sample.value
            monitor.restingKcalPerDay?.let { kcal ->
                monitor.readings.lastOrNull()?.let { resting[dateOf(it.epochSeconds)] = kcal }
            }
        }

        val dates = (
            stepsPerType.keys.map { it.first } + heartRates.keys + stress.keys + battery.keys + respiration.keys + pulseOx.keys +
                measuredResting.keys
            ).toSortedSet()
        return dates.associateWith { date ->
            val bpm = heartRates[date].orEmpty().sorted()
            val restingHr = measuredResting[date]?.second ?: if (bpm.size >= MIN_RESTING_SAMPLES) {
                bpm.take((bpm.size * RESTING_FRACTION).toInt().coerceAtLeast(1)).average().toInt()
            } else {
                null
            }
            val stressValues = stress[date].orEmpty()
            val batteryValues = battery[date].orEmpty()
            DayStats(
                date = date,
                steps = stepsPerType.filterKeys { it.first == date }.values.sum(),
                distanceMeters = distancePerType.filterKeys { it.first == date }.values.sum(),
                activeCalories = caloriesPerType.filterKeys { it.first == date }.values.sum(),
                restingKcalPerDay = resting[date],
                restingHeartRate = restingHr,
                averageStress = stressValues.map { it.second }.average().takeIf { !it.isNaN() }?.toInt(),
                latestStress = stressValues.maxByOrNull { it.first }?.second,
                stressSamples = stressValues.sortedBy { it.first },
                batterySamples = batteryValues.sortedBy { it.first },
                heartRateSamples = timedHeartRates[date].orEmpty().sortedBy { it.first },
                respirationSamples = respiration[date].orEmpty().sortedBy { it.first },
                pulseOxSamples = pulseOx[date].orEmpty().sortedBy { it.first },
                hourlySteps = hourlyStepsOf(date, stepCounts, zone),
                bodyBattery = batteryValues.maxByOrNull { it.first }?.second,
                bodyBatteryPeak = batteryValues.maxOfOrNull { it.second },
                respiration = respiration[date]?.maxByOrNull { it.first }?.second,
                pulseOx = pulseOx[date]?.maxByOrNull { it.first }?.second,
                moderateMinutes = moderate[date] ?: 0,
                vigorousMinutes = vigorous[date] ?: 0,
            )
        }
    }
}

/** Reads the raw FIT files kept by the sync, parses each once, and republishes after every sync. */
@Singleton
internal class FitLibrary @Inject constructor(
    private val connection: WatchConnection,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val monitorCache = ConcurrentHashMap<String, MonitorData>()
    private val activityCache = ConcurrentHashMap<String, ParsedActivity>()
    private val mutableSnapshot = MutableStateFlow(LibrarySnapshot.Empty)

    val snapshot: StateFlow<LibrarySnapshot> = mutableSnapshot.asStateFlow()

    init {
        scope.launch { reload() }
        scope.launch {
            connection.state.collect { state -> if (state is SyncState.Finished) reload() }
        }
    }

    /**
     * Stores activity files taken from a Garmin account export and shows them like the ones synced from the watch.
     * Files that are not valid activities, or that are already stored, are skipped. Returns how many were added.
     */
    fun importActivities(files: Map<String, ByteArray>): Int {
        var added = 0
        files.forEach { (name, bytes) ->
            if (runCatching { ActivityDecoder.decode(FitParser.parse(bytes)) }.getOrNull() == null) return@forEach
            val target = "${ACTIVITY_PREFIX}import_${name.substringAfterLast('/').substringBeforeLast('.')}.fit"
            if (!connection.storage.has(target)) {
                connection.storage.save(target, bytes)
                added++
            }
        }
        if (added > 0) reload()
        return added
    }

    private fun reload() {
        val monitors = ArrayList<MonitorData>()
        val activities = ArrayList<ParsedActivity>()
        for (file in connection.storage.files()) {
            when {
                file.name.startsWith(MONITOR_PREFIX) -> monitorOf(file)?.let { monitors += it }
                file.name.startsWith(ACTIVITY_PREFIX) -> activityOf(file)?.let { activities += it }
            }
        }
        mutableSnapshot.value = LibrarySnapshot(
            days = DayAggregator.aggregate(monitors, ZoneId.systemDefault()),
            activities = activities.sortedByDescending { it.startEpochSeconds },
        )
    }

    private fun monitorOf(file: File): MonitorData? =
        monitorCache[file.name] ?: runCatching { MonitorDecoder.decode(FitParser.parse(file.readBytes())) }
            .getOrNull()?.also { monitorCache[file.name] = it }

    private fun activityOf(file: File): ParsedActivity? =
        activityCache[file.name] ?: runCatching { ActivityDecoder.decode(FitParser.parse(file.readBytes())) }
            .getOrNull()?.also { activityCache[file.name] = it }

    private companion object {
        const val MONITOR_PREFIX = "Monitor_"
        const val ACTIVITY_PREFIX = "Activity_"
    }
}
