package app.pulse.core.data.repository

import app.pulse.core.data.library.FitLibrary
import app.pulse.core.model.DetailStat
import app.pulse.core.model.DetailStatKind
import app.pulse.core.model.GeoPoint
import app.pulse.core.model.Lap
import app.pulse.core.model.LoadBucket
import app.pulse.core.model.TrainingEffectLabel
import app.pulse.core.model.WeekSummary
import app.pulse.core.model.Workout
import app.pulse.core.model.WorkoutDetail
import app.pulse.core.model.WorkoutEdit
import app.pulse.core.model.WorkoutType
import app.pulse.core.model.ZoneTime
import app.pulse.core.watch.fit.GpxWriter
import app.pulse.core.watch.fit.GradeAdjustedPace
import app.pulse.core.watch.fit.ParsedActivity
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import javax.inject.Inject
import kotlin.math.roundToInt

/** Workouts recorded by the watch (parsed from activity FIT files) merged with those logged by hand. */
internal class WorkoutRepositoryImpl @Inject constructor(
    private val library: FitLibrary,
    private val manualStore: ManualWorkoutStore,
    private val importedStore: ImportedWorkoutStore,
    private val editStore: WorkoutEditStore,
) : WorkoutRepository {

    /** Every workout as the watch, the export and the manual log recorded it, before the user's changes. */
    private val recordedWorkouts: Flow<List<Workout>> =
        combine(library.snapshot, manualStore.records, importedStore.records) { snapshot, manual, imported ->
            val zone = ZoneId.systemDefault()
            // A FIT file only names the sport profile ("Run"); the account's own title, which Garmin builds from the
            // place (like "Chisinau Run"), is in the export's table, so it wins when the same run is found there.
            val watchWorkouts = snapshot.activities.map { it.toWorkout(zone) }.map { workout ->
                imported.firstOrNull { workout.overlaps(it) }
                    ?.takeIf { it.title.isNotBlank() }
                    ?.let { workout.copy(title = GarminCsvParser.englishTitle(it.title)) } ?: workout
            }
            val historic = imported.filter { record -> watchWorkouts.none { it.overlaps(record) } }.map { it.toWorkout() }
            (watchWorkouts + manual.map { it.toWorkout() } + historic).sortedByDescending { it.startedAt }
        }

    /** The workouts with the user's changes applied (new name, time, distance...) and the deleted ones left out. */
    private val allWorkouts: Flow<List<Workout>> = combine(recordedWorkouts, editStore.edits) { recorded, edits ->
        recorded.mapNotNull { workout ->
            val edit = edits[workout.id] ?: return@mapNotNull workout
            if (edit.deleted) return@mapNotNull null
            workout.copy(
                title = edit.title.ifBlank { workout.title },
                type = runCatching { WorkoutType.valueOf(edit.type) }.getOrDefault(workout.type),
                startedAt = runCatching { LocalDateTime.parse(edit.startedAtIso) }.getOrDefault(workout.startedAt),
                durationSeconds = edit.durationSeconds.takeIf { it > 0 } ?: workout.durationSeconds,
                distanceMeters = edit.distanceMeters ?: workout.distanceMeters,
                note = edit.note,
                edited = true,
            )
        }.sortedByDescending { it.startedAt }
    }

    override suspend fun editWorkout(id: String, edit: WorkoutEdit) = editStore.put(
        id,
        WorkoutEditRecord(
            title = edit.title,
            type = edit.type.name,
            startedAtIso = edit.startedAt.toString(),
            durationSeconds = edit.durationSeconds,
            distanceMeters = edit.distanceMeters,
            calories = edit.calories,
            note = edit.note,
        ),
    )

    override suspend fun resetWorkout(id: String) = editStore.remove(id)

    override suspend fun deleteWorkout(id: String) {
        val known = editStore.edits.value[id] ?: WorkoutEditRecord()
        editStore.put(id, known.copy(deleted = true))
    }

    /** The watch may later list a workout that was imported from the CSV; keep only one copy. */
    private fun Workout.overlaps(record: ImportedWorkoutRecord): Boolean =
        kotlin.math.abs(java.time.Duration.between(startedAt, LocalDateTime.parse(record.startedAtIso)).seconds) < DUPLICATE_WINDOW_SECONDS

    override fun observeWorkouts(): Flow<List<Workout>> = allWorkouts

    override fun observeWorkoutDetail(id: String): Flow<WorkoutDetail?> =
        combine(library.snapshot, allWorkouts, manualStore.records, recordedWorkouts, editStore.edits) { values ->
            val snapshot = values[0] as app.pulse.core.data.library.LibrarySnapshot
            @Suppress("UNCHECKED_CAST")
            val workouts = values[1] as List<Workout>
            @Suppress("UNCHECKED_CAST")
            val manual = values[2] as List<ManualWorkoutRecord>
            @Suppress("UNCHECKED_CAST")
            val recorded = values[3] as List<Workout>
            @Suppress("UNCHECKED_CAST")
            val edits = values[4] as Map<String, WorkoutEditRecord>
            val workout = workouts.firstOrNull { it.id == id } ?: return@combine null
            // Matching against the export uses the time the watch recorded, not one the user changed.
            val recordedWorkout = recorded.firstOrNull { it.id == id } ?: workout
            val detail: WorkoutDetail? = if (id.startsWith(IMPORTED_PREFIX)) {
                importedStore.records.value.firstOrNull { it.id == id }?.let { importedDetail(workout, it) }
            } else if (workout.isManual) {
                manualDetail(workout, manual.firstOrNull { it.id == id })
            } else {
                val activity = snapshot.activities.firstOrNull { it.id() == id } ?: return@combine null
                val others = workouts.filter { it.id != id && !it.isManual }
                val base = activity.toDetail(workout, others)
                // The same run may also be in the Garmin export, whose table has figures the file does not (cadence, stride...).
                val record = importedStore.records.value.firstOrNull { recordedWorkout.overlaps(it) }
                if (record == null) {
                    base
                } else {
                    val extra = record.extraStats().filter { stat -> base.extraStats.none { it.kind == stat.kind } }
                    base.copy(extraStats = base.extraStats + extra, calories = base.calories ?: record.calories)
                }
            }
            edits[id]?.calories?.let { calories -> detail?.copy(calories = calories) } ?: detail
        }

    override fun observeWeekSummary(): Flow<WeekSummary> = allWorkouts.map { list ->
        val today = LocalDate.now()
        // The last seven days ending today, oldest first: a calendar week is empty for most of Monday.
        val start = today.minusDays(DAYS_IN_WEEK - 1L)
        val week = list.filter { !it.startedAt.toLocalDate().isBefore(start) }
        val focusStart = today.minusDays(FOCUS_WEEKS * DAYS_IN_WEEK - 1L)
        val focus = list.filter { !it.startedAt.toLocalDate().isBefore(focusStart) }
        val byDay = IntArray(DAYS_IN_WEEK)
        week.forEach { byDay[java.time.temporal.ChronoUnit.DAYS.between(start, it.startedAt.toLocalDate()).toInt()] += it.load }
        WeekSummary(
            activeSeconds = week.sumOf { it.durationSeconds },
            load = week.sumOf { it.load },
            workoutCount = week.size,
            loadByDay = byDay.toList(),
            todayIndex = DAYS_IN_WEEK - 1,
            // Like the original's load focus, the three bars look at the last four weeks, so a few rest days do not empty them.
            lowAerobic = LoadBucket(focus.filter { it.aerobicEffect < HIGH_AEROBIC_EFFECT }.sumOf { it.load }, 40 * FOCUS_WEEKS, 130 * FOCUS_WEEKS),
            highAerobic = LoadBucket(focus.filter { it.aerobicEffect >= HIGH_AEROBIC_EFFECT }.sumOf { it.load }, 60 * FOCUS_WEEKS, 160 * FOCUS_WEEKS),
            anaerobic = LoadBucket(focus.sumOf { (it.anaerobicEffect * ANAEROBIC_SCALE).roundToInt() }, 40 * FOCUS_WEEKS, 120 * FOCUS_WEEKS),
        )
    }

    private fun ParsedActivity.toWorkout(zone: ZoneId): Workout {
        val aerobic = aerobicEffect ?: estimatedEffect()
        return Workout(
            id = id(),
            type = workoutType(),
            title = name.orEmpty(),
            startedAt = LocalDateTime.ofInstant(Instant.ofEpochSecond(startEpochSeconds), zone),
            durationSeconds = activeSeconds(),
            distanceMeters = distanceMeters.roundToInt().takeIf { it > 0 },
            aerobicEffect = aerobic,
            anaerobicEffect = anaerobicEffect ?: 0.0,
            load = estimatedLoad(),
            effect = when {
                aerobic < 2.0 -> TrainingEffectLabel.Recovery
                aerobic < 3.0 -> TrainingEffectLabel.Maintaining
                aerobic < 4.0 -> TrainingEffectLabel.Improving
                else -> TrainingEffectLabel.HighlyImproving
            },
        )
    }

    private fun ParsedActivity.activeSeconds(): Int = timerSeconds.takeIf { it > 0 } ?: elapsedSeconds

    private fun ParsedActivity.workoutType(): WorkoutType = when (sport) {
        SPORT_RUNNING -> WorkoutType.Run
        SPORT_CYCLING -> WorkoutType.Ride
        SPORT_WALKING -> WorkoutType.Walk
        SPORT_HIKING -> WorkoutType.Hike
        SPORT_FITNESS_EQUIPMENT -> WorkoutType.Cardio
        SPORT_SWIMMING -> WorkoutType.Swim
        SPORT_ROWING -> WorkoutType.Rowing
        SPORT_TRAINING -> WorkoutType.Strength
        else -> WorkoutType.Other
    }

    /** Heart-rate weighted minutes; the watch's own load figure is computed on Garmin's servers. */
    private fun ParsedActivity.estimatedLoad(): Int {
        val ratio = ((averageHeartRate ?: DEFAULT_HR) - REST_HR) / HR_RESERVE
        return (activeSeconds() / SECONDS_PER_MINUTE * ratio.coerceIn(MIN_RATIO, 1f) * LOAD_FACTOR).roundToInt()
    }

    private fun ParsedActivity.estimatedEffect(): Double {
        val ratio = ((averageHeartRate ?: DEFAULT_HR) - REST_HR) / HR_RESERVE.toDouble()
        val hours = activeSeconds() / SECONDS_PER_HOUR
        return (ratio.coerceIn(0.0, 1.0) * 3.0 + hours.coerceAtMost(2.0)).coerceIn(0.5, 5.0)
    }

    private fun ParsedActivity.toDetail(workout: Workout, others: List<Workout>): WorkoutDetail {
        val maxHr = (maxHeartRate ?: DEFAULT_MAX_HR).coerceAtLeast(DEFAULT_MAX_HR)
        val hr = records.mapNotNull { it.heartRate }
        val zones = (1..ZONE_COUNT).map { zone ->
            val low = maxHr * (ZONE_FLOOR + (zone - 1) * ZONE_STEP)
            val high = maxHr * (ZONE_FLOOR + zone * ZONE_STEP)
            ZoneTime(zone, hr.count { it >= low && (zone == ZONE_COUNT || it < high) })
        }
        val average = others.take(LOAD_COMPARE_COUNT).map { it.load }.average().takeIf { !it.isNaN() && it > 0 }
        return WorkoutDetail(
            workout = workout,
            averageHeartRate = averageHeartRate,
            ascentMeters = ascentMeters,
            calories = calories,
            recoveryHours = (workout.load / RECOVERY_DIVISOR).coerceAtLeast(1),
            loadVersusAveragePercent = average?.let { ((workout.load / it - 1) * 100).roundToInt() } ?: 0,
            heartRateSeries = downsample(hr, SERIES_POINTS),
            paceSeries = downsample(
                records.mapNotNull { it.speedMetersPerSecond?.takeIf { s -> s > MIN_SPEED }?.let { s -> (1_000 / s).roundToInt() } },
                SERIES_POINTS,
            ),
            zones = zones,
            laps = laps.mapIndexed { index, lap ->
                Lap(
                    index = index + 1,
                    paceSecondsPerKm = if (lap.distanceMeters > 0) (lap.durationSeconds * 1_000 / lap.distanceMeters).roundToInt() else 0,
                    averageHeartRate = lap.averageHeartRate ?: 0,
                )
            },
            route = downsample(
                records.mapNotNull { r -> r.latitude?.let { lat -> r.longitude?.let { lon -> GeoPoint(lat, lon) } } },
                ROUTE_POINTS,
            ),
            extraStats = fileStats(),
            altitudeSeries = downsample(records.mapNotNull { it.altitudeMeters?.roundToInt() }, SERIES_POINTS),
            canExportGpx = records.count { it.latitude != null } >= 2,
        )
    }

    /** The workout as a GPX file for sharing, or null when it has no GPS track. */
    override suspend fun exportGpx(id: String): Pair<String, String>? {
        val activity = library.snapshot.value.activities.firstOrNull { it.id() == id } ?: return null
        val workout = allWorkouts.first().firstOrNull { it.id == id }
        val name = workout?.title?.ifBlank { null } ?: activity.name ?: "Workout"
        val text = GpxWriter.write(activity, name) ?: return null
        val stamp = LocalDateTime.ofInstant(Instant.ofEpochSecond(activity.startEpochSeconds), ZoneId.systemDefault())
        return "workout-${stamp.toLocalDate()}-${stamp.hour}${"%02d".format(stamp.minute)}.gpx" to text
    }

    private fun <T> downsample(values: List<T>, target: Int): List<T> {
        if (values.size <= target) return values
        val step = values.size.toDouble() / target
        return (0 until target).map { values[(it * step).toInt()] }
    }

    private fun ManualWorkoutRecord.toWorkout(): Workout = Workout(
        id = id,
        type = WorkoutType.valueOf(type),
        title = "",
        startedAt = LocalDateTime.parse(startedAtIso),
        durationSeconds = durationSeconds,
        distanceMeters = distanceMeters,
        aerobicEffect = effort / EFFORT_TO_EFFECT,
        anaerobicEffect = (effort - ANAEROBIC_THRESHOLD).coerceAtLeast(0) * ANAEROBIC_STEP,
        load = (durationSeconds / SECONDS_PER_MINUTE * effort * LOAD_PER_EFFORT_MINUTE).roundToInt(),
        effect = when {
            effort <= 3 -> TrainingEffectLabel.Recovery
            effort <= 5 -> TrainingEffectLabel.Maintaining
            effort <= 8 -> TrainingEffectLabel.Improving
            else -> TrainingEffectLabel.HighlyImproving
        },
        isManual = true,
    )

    private fun ImportedWorkoutRecord.toWorkout(): Workout {
        val aerobic = aerobicEffect ?: 0.0
        val ratio = ((averageHeartRate ?: DEFAULT_HR) - REST_HR) / HR_RESERVE
        return Workout(
            id = id,
            type = WorkoutType.valueOf(type),
            title = GarminCsvParser.englishTitle(title),
            startedAt = LocalDateTime.parse(startedAtIso),
            durationSeconds = durationSeconds,
            distanceMeters = distanceMeters,
            aerobicEffect = aerobic,
            anaerobicEffect = 0.0,
            load = (durationSeconds / SECONDS_PER_MINUTE * ratio.coerceIn(MIN_RATIO, 1f) * LOAD_FACTOR).roundToInt(),
            effect = when {
                aerobic < 2.0 -> TrainingEffectLabel.Recovery
                aerobic < 3.0 -> TrainingEffectLabel.Maintaining
                aerobic < 4.0 -> TrainingEffectLabel.Improving
                else -> TrainingEffectLabel.HighlyImproving
            },
        )
    }

    private fun importedDetail(workout: Workout, record: ImportedWorkoutRecord) = WorkoutDetail(
        workout = workout,
        averageHeartRate = record.averageHeartRate,
        ascentMeters = record.ascentMeters ?: 0,
        calories = record.calories,
        recoveryHours = (workout.load / RECOVERY_DIVISOR).coerceAtLeast(1),
        loadVersusAveragePercent = 0,
        heartRateSeries = emptyList(),
        paceSeries = emptyList(),
        zones = emptyList(),
        laps = emptyList(),
        route = emptyList(),
        extraStats = record.extraStats(),
    )

    /** The figures the watch's own file carries for this activity, in the units the detail screen expects. */
    private fun ParsedActivity.fileStats(): List<DetailStat> = listOfNotNull(
        bestPaceSeconds?.let { DetailStat(DetailStatKind.BestPace, it.toDouble()) },
        averageCadence?.takeIf { it > 0 }?.let { DetailStat(DetailStatKind.AverageCadence, it.toDouble()) },
        maxCadence?.takeIf { it > 0 }?.let { DetailStat(DetailStatKind.MaxCadence, it.toDouble()) },
        strideMeters?.takeIf { it > 0 }?.let { DetailStat(DetailStatKind.StrideLength, it) },
        verticalRatio?.takeIf { it > 0 }?.let { DetailStat(DetailStatKind.VerticalRatio, it) },
        verticalOscillationCm?.takeIf { it > 0 }?.let { DetailStat(DetailStatKind.VerticalOscillation, it) },
        groundContactMs?.takeIf { it > 0 }?.let { DetailStat(DetailStatKind.GroundContactTime, it.toDouble()) },
        averagePower?.takeIf { it > 0 }?.let { DetailStat(DetailStatKind.AveragePower, it.toDouble()) },
        maxPower?.takeIf { it > 0 }?.let { DetailStat(DetailStatKind.MaxPower, it.toDouble()) },
        descentMeters?.let { DetailStat(DetailStatKind.Descent, it.toDouble()) },
        lapCount.takeIf { it > 0 }?.let { DetailStat(DetailStatKind.LapCount, it.toDouble()) },
        normalizedPower?.let { DetailStat(DetailStatKind.NormalizedPower, it.toDouble()) },
        bodyBatteryChange?.let { DetailStat(DetailStatKind.BodyBatteryDrop, it.toDouble()) },
        averageTemperature?.let { DetailStat(DetailStatKind.AverageTemperature, it.toDouble()) },
        // Only for movement on foot, where the slope changes the effort in the way the correction assumes.
        GradeAdjustedPace.averageSecondsPerKm(records).takeIf { workoutType() in ON_FOOT }?.let { DetailStat(DetailStatKind.GradeAdjustedPace, it.toDouble()) },
    )

    private fun ImportedWorkoutRecord.extraStats(): List<DetailStat> = listOfNotNull(
        bestPaceSeconds?.let { DetailStat(DetailStatKind.BestPace, it.toDouble()) },
        averageCadence?.let { DetailStat(DetailStatKind.AverageCadence, it.toDouble()) },
        maxCadence?.let { DetailStat(DetailStatKind.MaxCadence, it.toDouble()) },
        strideMeters?.let { DetailStat(DetailStatKind.StrideLength, it) },
        verticalRatio?.let { DetailStat(DetailStatKind.VerticalRatio, it) },
        verticalOscillationCm?.let { DetailStat(DetailStatKind.VerticalOscillation, it) },
        groundContactMs?.let { DetailStat(DetailStatKind.GroundContactTime, it.toDouble()) },
        averagePower?.takeIf { it > 0 }?.let { DetailStat(DetailStatKind.AveragePower, it.toDouble()) },
        maxPower?.takeIf { it > 0 }?.let { DetailStat(DetailStatKind.MaxPower, it.toDouble()) },
        bodyBatteryDrop?.let { DetailStat(DetailStatKind.BodyBatteryDrop, it.toDouble()) },
        descentMeters?.let { DetailStat(DetailStatKind.Descent, it.toDouble()) },
        lapCount?.let { DetailStat(DetailStatKind.LapCount, it.toDouble()) },
    )

    private fun manualDetail(workout: Workout, record: ManualWorkoutRecord?) = WorkoutDetail(
        workout = workout,
        averageHeartRate = record?.averageHeartRate,
        ascentMeters = 0,
        calories = null,
        recoveryHours = workout.load / RECOVERY_DIVISOR,
        loadVersusAveragePercent = 0,
        heartRateSeries = emptyList(),
        paceSeries = emptyList(),
        zones = emptyList(),
        laps = emptyList(),
        route = emptyList(),
    )

    private companion object {
        const val IMPORTED_PREFIX = "g-"
        const val DUPLICATE_WINDOW_SECONDS = 180L
        val ON_FOOT = setOf(WorkoutType.Run, WorkoutType.Walk, WorkoutType.Hike)
        const val DAYS_IN_WEEK = 7
        const val FOCUS_WEEKS = 4
        const val HIGH_AEROBIC_EFFECT = 3.0
        const val ANAEROBIC_SCALE = 40
        const val EFFORT_TO_EFFECT = 2.5
        const val ANAEROBIC_THRESHOLD = 7
        const val ANAEROBIC_STEP = 0.8
        const val SECONDS_PER_MINUTE = 60f
        const val SECONDS_PER_HOUR = 3_600.0
        const val LOAD_PER_EFFORT_MINUTE = 0.45f
        const val RECOVERY_DIVISOR = 5
        const val SPORT_RUNNING = 1
        const val SPORT_CYCLING = 2
        const val SPORT_FITNESS_EQUIPMENT = 4
        const val SPORT_SWIMMING = 5
        const val SPORT_ROWING = 15
        const val SPORT_TRAINING = 10
        const val SPORT_WALKING = 11
        const val SPORT_HIKING = 17
        const val DEFAULT_HR = 120
        const val REST_HR = 55
        const val HR_RESERVE = 135f
        const val MIN_RATIO = 0.2f
        const val LOAD_FACTOR = 1.6f
        const val DEFAULT_MAX_HR = 185
        const val ZONE_COUNT = 5
        const val ZONE_FLOOR = 0.5
        const val ZONE_STEP = 0.1
        const val LOAD_COMPARE_COUNT = 10
        const val SERIES_POINTS = 120
        const val ROUTE_POINTS = 300
        const val MIN_SPEED = 0.5
    }
}

/** Stable identifier for an activity: its start time. */
internal fun ParsedActivity.id(): String = "a-$startEpochSeconds"
