package app.pulse.core.data.repository

import app.pulse.core.data.library.DayStats
import app.pulse.core.data.library.FitLibrary
import app.pulse.core.data.library.LibrarySnapshot
import app.pulse.core.model.DailySummary
import app.pulse.core.model.DayRecord
import app.pulse.core.model.MetricTrend
import app.pulse.core.model.PersonalRecord
import app.pulse.core.model.RecordKind
import app.pulse.core.model.RecordSport
import app.pulse.core.model.BatterySample
import app.pulse.core.model.DaySample
import app.pulse.core.model.TodayDetail
import app.pulse.core.model.WeightPoint
import app.pulse.core.model.WorkoutHeartRate
import app.pulse.core.model.BodyBatteryDay
import app.pulse.core.model.StressBand
import app.pulse.core.model.StressDay
import app.pulse.core.model.StressSample
import app.pulse.core.model.TrendMetric
import app.pulse.core.model.Workout
import app.pulse.core.watch.fit.ActivityRecord
import app.pulse.core.watch.fit.ParsedActivity
import app.pulse.core.watch.sync.LiveFigures
import app.pulse.core.watch.sync.WatchConnection
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.YearMonth
import java.time.ZoneId
import javax.inject.Inject
import kotlin.math.roundToInt

/** What the live link reported on each day; the fallback for days whose monitoring file never arrived. */
internal class LiveDays(
    val steps: Map<LocalDate, Int> = emptyMap(),
    val floors: Map<LocalDate, Int> = emptyMap(),
    val calories: Map<LocalDate, Int> = emptyMap(),
    val batteryPeak: Map<LocalDate, Int> = emptyMap(),
    val stress: Map<LocalDate, Int> = emptyMap(),
    private val intensityWeek: Map<LocalDate, Int> = emptyMap(),
) {
    /** A day's intensity minutes: the rise of the week's total over the day before, or the whole total on a week's first day. */
    fun intensity(date: LocalDate): Int? {
        val end = intensityWeek[date] ?: return null
        val before = intensityWeek[date.minusDays(1)]
        return if (date.dayOfWeek == java.time.DayOfWeek.MONDAY || before == null || before > end) end else end - before
    }
}

internal fun WatchConnection.liveDays(): Flow<LiveDays> = combine(
    liveStepsByDay, liveFloorsByDay, liveCaloriesByDay, liveBatteryPeakByDay, liveStressByDay, liveIntensityWeekByDay,
) { values ->
    @Suppress("UNCHECKED_CAST")
    LiveDays(
        values[0] as Map<LocalDate, Int>, values[1] as Map<LocalDate, Int>, values[2] as Map<LocalDate, Int>,
        values[3] as Map<LocalDate, Int>, values[4] as Map<LocalDate, Int>, values[5] as Map<LocalDate, Int>,
    )
}

internal class FitDailyMetricsRepository @Inject constructor(
    private val library: FitLibrary,
    private val importedResting: ImportedRestingHeartRateStore,
    private val importedFitness: ImportedFitnessStore,
    private val importedSteps: ImportedStepsStore,
    private val importedFloors: ImportedFloorsStore,
    private val bodyLog: BodyLogStore,
    private val connection: WatchConnection,
) : DailyMetricsRepository {

    override fun observeToday(): Flow<DailySummary> =
        combine(baseSummary(), bodyLog.log, importedFitness.profile, connection.liveFigures, library.snapshot) { base, log, fitness, live, snapshot ->
        val weights = log.weights
        // The watch pushes today's totals as they change, the way the original app gets them; the files only carry
        // the data once the watch has closed them. Whichever is further along is the better figure.
        val fresh = live.takeIf { it.updatedAtMillis > 0 && Instant.ofEpochMilli(it.updatedAtMillis).atZone(ZoneId.systemDefault()).toLocalDate() == LocalDate.now() }
        android.util.Log.d("PulseHome", "Today's steps: files ${base.steps}, live ${live.steps} (updated ${live.updatedAtMillis}), used ${fresh?.steps}")
        val summary = if (fresh == null) base else base.copy(
            steps = maxOf(base.steps, fresh.steps ?: 0),
            // The live channels carry no distance. Until a closed file brings the watch's own figure (which it calibrates
            // from your runs), the steps beyond what the files cover are converted with your recent distance per step.
            distanceKm = base.distanceKm + maxOf(0, (fresh.steps ?: 0) - base.steps) * metersPerStep(snapshot.days, LocalDate.now()) / METERS_PER_KM,
            stepsGoal = fresh.stepGoal?.takeIf { it > 0 } ?: base.stepsGoal,
            floors = maxOf(base.floors, fresh.floorsClimbed ?: 0),
            floorsGoal = fresh.floorsGoal?.takeIf { it > 0 } ?: base.floorsGoal,
            calories = fresh.totalCalories?.takeIf { it > 0 } ?: base.calories,
            stress = fresh.stress ?: base.stress,
            bodyBattery = fresh.bodyBattery ?: base.bodyBattery,
            heartRate = fresh.heartRate,
            intensityMinutesWeek = maxOf(base.intensityMinutesWeek, fresh.intensityWeek ?: 0),
            intensityGoal = fresh.intensityGoal?.takeIf { it > 0 } ?: base.intensityGoal,
        )
        // With no closed file for today the level on waking is the highest reading the watch has pushed since midnight.
        val pushedPeak = connection.liveBatterySamples.maxOfOrNull { it.second }
        summary.copy(
            bodyBatteryAtWake = maxOf(summary.bodyBatteryAtWake, pushedPeak ?: 0),
            weightKg = weights.lastOrNull()?.kg,
            weightChangeKg = if (weights.size >= 2) weights.last().kg - weights[weights.size - 2].kg else null,
            hydrationMl = log.waterOn(LocalDate.now()),
            vo2Max = fitness.vo2Max?.roundToInt(),
        )
    }

    private fun baseSummary(): Flow<DailySummary> =
        combine(
            library.snapshot,
            importedResting.points,
            importedFitness.profile,
            importedSteps.series,
            importedFloors.series,
        ) { snapshot, weekly, fitness, stepSeries, floorSeries ->
        val today = LocalDate.now()
        val stats = snapshot.days[today]
        val fromWatch = (0 until RESTING_WINDOW_DAYS)
            .mapNotNull { snapshot.days[today.minusDays(it.toLong())]?.restingHeartRate }
        val imported = weekly.takeLast(IMPORTED_WINDOW_WEEKS).map { it.bpm }
        val recentResting = fromWatch.ifEmpty { imported }
        val resting = stats?.restingHeartRate ?: fromWatch.firstOrNull() ?: weekly.lastOrNull()?.bpm ?: 0
        val battery = stats?.bodyBattery ?: 0
        val stress = stats?.latestStress ?: stats?.averageStress ?: 0
        DailySummary(
            date = today,
            steps = maxOf(stats?.steps ?: 0, stepSeries.daily()[today] ?: 0),
            stepsGoal = stepSeries.goalOn(today) ?: STEPS_GOAL,
            distanceKm = (stats?.distanceMeters ?: 0.0) / METERS_PER_KM,
            distanceGoalKm = DISTANCE_GOAL_KM,
            floors = floorSeries.daily()[today] ?: 0,
            floorsGoal = floorSeries.goalOn(today) ?: FLOORS_GOAL,
            restingHeartRate = resting,
            restingHeartRateAverage = recentResting.average().takeIf { !it.isNaN() }?.roundToInt() ?: resting,
            stress = stress,
            calories = stats.totalCalories(),
            bodyBattery = battery,
            bodyBatteryAtWake = stats?.bodyBatteryPeak ?: battery,
            readiness = if (stats?.bodyBattery != null) readiness(battery, stats.averageStress) else 0,
            fitnessAge = FitnessAgeEstimator.estimate(fitness.fitnessAge, restingHistory(weekly, snapshot.days)),
            actualAge = 0,
            respiration = stats?.respiration,
            pulseOx = stats?.pulseOx,
            intensityMinutesWeek = generateSequence(today.with(java.time.DayOfWeek.MONDAY)) { it.plusDays(1) }
                .takeWhile { !it.isAfter(today) }
                .sumOf { snapshot.days[it]?.intensityMinutes ?: 0 },
        )
    }

    /** Every resting heart rate known by date: the Garmin export's, overridden by what the watch measured itself. */
    private fun restingHistory(imported: List<RestingHeartRatePoint>, days: Map<LocalDate, DayStats>): Map<LocalDate, Int> {
        val byDate = HashMap<LocalDate, Int>()
        imported.forEach { point -> runCatching { LocalDate.parse(point.date) }.getOrNull()?.let { byDate[it] = point.bpm } }
        days.forEach { (date, stats) -> stats.restingHeartRate?.let { byDate[date] = it } }
        return byDate
    }

    /** Distance per step over the last two weeks of complete days, which carries the watch's own calibration. */
    private fun metersPerStep(days: Map<LocalDate, DayStats>, today: LocalDate): Double = strideMeters(days, today)

    private fun DayStats?.totalCalories(): Int {
        if (this == null) return 0
        val secondsToday = LocalTime.now().toSecondOfDay()
        val resting = restingKcalPerDay?.let { it * secondsToday / SECONDS_PER_DAY } ?: 0
        return resting + activeCalories
    }

    /** Body battery blended with the day's average stress; the watch's own readiness score is computed server-side. */
    private fun readiness(bodyBattery: Int, averageStress: Int?): Int =
        (bodyBattery * BATTERY_WEIGHT + (100 - (averageStress ?: NEUTRAL_STRESS)) * (1 - BATTERY_WEIGHT)).roundToInt().coerceIn(0, 100)

    private companion object {
        const val STEPS_GOAL = 10_000
        const val DISTANCE_GOAL_KM = 8.0
        const val FLOORS_GOAL = 10
        const val METERS_PER_KM = 1_000.0
        const val RESTING_WINDOW_DAYS = 7
        const val IMPORTED_WINDOW_WEEKS = 8
        const val SECONDS_PER_DAY = 86_400
        const val BATTERY_WEIGHT = 0.7
        const val NEUTRAL_STRESS = 30
    }
}

internal class FitDayHistoryRepository @Inject constructor(
    private val library: FitLibrary,
    private val workouts: WorkoutRepository,
    private val imported: ImportedWorkoutStore,
    private val importedSteps: ImportedStepsStore,
    private val importedFloors: ImportedFloorsStore,
    private val importedStress: ImportedStressStore,
    private val connection: WatchConnection,
) : DayHistoryRepository {

    override fun observeMonth(month: YearMonth): Flow<List<DayRecord>> =
        combine(
            library.snapshot,
            workouts.observeWorkouts(),
            imported.records,
            importedSteps.series,
            importedFloors.series,
            importedStress.series,
            connection.liveFigures,
            connection.liveDays(),
        ) { values ->
            val snapshot = values[0] as LibrarySnapshot
            @Suppress("UNCHECKED_CAST")
            val all = values[1] as List<Workout>
            @Suppress("UNCHECKED_CAST")
            val importedRecords = values[2] as List<ImportedWorkoutRecord>
            val stepSeries = values[3] as StepsSeries
            val floorSeries = values[4] as StepsSeries
            val dailyStress = (values[5] as StepsSeries).daily()
            val dailySteps = stepSeries.daily()
            val dailyFloors = floorSeries.daily()
            val today = LocalDate.now()
            val live = freshLive(values[6] as LiveFigures)
            val liveDays = values[7] as LiveDays
            val byDate = all.groupBy { it.startedAt.toLocalDate() }
            // Days the watch no longer lists still know the steps recorded during imported workouts.
            val workoutSteps = importedRecords.groupBy { LocalDate.parse(it.startedAtIso.substringBefore('T')) }
                .mapValues { (_, list) -> list.sumOf { it.steps ?: 0 } }
            (1..month.lengthOfMonth())
                .map { month.atDay(it) }
                .filter { !it.isAfter(today) }
                .map { date ->
                    val stats = snapshot.days[date]
                    DayRecord(
                        date = date,
                        // Today also takes what the watch pushed live, which is ahead of its saved files.
                        steps = maxOf(stats?.steps ?: 0, workoutSteps[date] ?: 0, dailySteps[date] ?: 0, liveDays.steps[date] ?: 0, if (date == today) live?.steps ?: 0 else 0),
                        floors = maxOf(dailyFloors[date] ?: 0, liveDays.floors[date] ?: 0, if (date == today) live?.floorsClimbed ?: 0 else 0),
                        stress = stats?.averageStress ?: dailyStress[date] ?: liveDays.stress[date] ?: 0,
                        workoutIds = byDate[date].orEmpty().map { it.id },
                        stepsGoal = (if (date == today) live?.stepGoal?.takeIf { it > 0 } else null) ?: stepSeries.goalOn(date) ?: DEFAULT_STEPS_GOAL,
                        floorsGoal = (if (date == today) live?.floorsGoal?.takeIf { it > 0 } else null) ?: floorSeries.goalOn(date) ?: DEFAULT_FLOORS_GOAL,
                    )
                }
        }

    override fun observeWorkouts(ids: List<String>): Flow<List<Workout>> =
        workouts.observeWorkouts().map { list -> list.filter { it.id in ids } }

    private companion object {
        const val DEFAULT_STEPS_GOAL = 10_000
        fun freshLive(live: LiveFigures): LiveFigures? = live.takeIf {
            it.updatedAtMillis > 0 && Instant.ofEpochMilli(it.updatedAtMillis).atZone(ZoneId.systemDefault()).toLocalDate() == LocalDate.now()
        }
        const val DEFAULT_FLOORS_GOAL = 10
    }
}

internal class FitTrendsRepository @Inject constructor(
    private val library: FitLibrary,
    private val importedSteps: ImportedStepsStore,
    private val importedFloors: ImportedFloorsStore,
    private val importedResting: ImportedRestingHeartRateStore,
    private val importedStress: ImportedStressStore,
    private val connection: WatchConnection,
    private val bodyLog: BodyLogStore,
    private val importedFitness: ImportedFitnessStore,
    private val importedWorkouts: ImportedWorkoutStore,
) : TrendsRepository {

    override fun observeTrend(metric: TrendMetric): Flow<MetricTrend> =
        combine(
            library.snapshot, importedSteps.series, importedFloors.series, importedResting.points, importedStress.series,
            connection.liveFigures, bodyLog.log, connection.liveDays(),
        ) { values ->
        val snapshot = values[0] as LibrarySnapshot
        val stepSeries = values[1] as StepsSeries
        val floorSeries = values[2] as StepsSeries
        @Suppress("UNCHECKED_CAST")
        val restingPoints = values[3] as List<RestingHeartRatePoint>
        val stressSeries = values[4] as StepsSeries
        val liveFigures = values[5] as LiveFigures
        val log = values[6] as BodyLog
        val liveDays = values[7] as LiveDays
        val weightByDate = log.weights.associate { LocalDate.parse(it.atIso.substringBefore('T')) to it.kg }
        val dailyStress = stressSeries.daily()
        val today = LocalDate.now()
        val live = liveFigures.takeIf {
            it.updatedAtMillis > 0 && Instant.ofEpochMilli(it.updatedAtMillis).atZone(ZoneId.systemDefault()).toLocalDate() == today
        }
        val dailySteps = stepSeries.daily()
        val dailyFloors = floorSeries.daily()
        val importedResting = restingPoints.associate { LocalDate.parse(it.date) to it.bpm }
        fun value(date: LocalDate): Float? = when (metric) {
            TrendMetric.Steps -> listOfNotNull(snapshot.days[date]?.steps, dailySteps[date], liveDays.steps[date], if (date == today) live?.steps else null).maxOrNull()?.toFloat()
            TrendMetric.Floors -> listOfNotNull(dailyFloors[date], liveDays.floors[date], if (date == today) live?.floorsClimbed else null).maxOrNull()?.toFloat()
            TrendMetric.HeartRate -> (snapshot.days[date]?.restingHeartRate ?: importedResting[date])?.toFloat()
            TrendMetric.Stress -> (snapshot.days[date]?.averageStress ?: dailyStress[date] ?: liveDays.stress[date])?.toFloat()
            TrendMetric.BodyBattery -> (snapshot.days[date]?.bodyBatteryPeak ?: liveDays.batteryPeak[date])?.toFloat()
            // The watch's own distance sits in files that can stay closed for days; steps carry on through the live
            // channel, so the day's distance is at least the steps at the stride the watch has been calibrated to.
            TrendMetric.Distance -> {
                val steps = listOfNotNull(snapshot.days[date]?.steps, dailySteps[date], liveDays.steps[date], if (date == today) live?.steps else null).maxOrNull() ?: 0
                val meters = maxOf(snapshot.days[date]?.distanceMeters ?: 0.0, steps * strideMeters(snapshot.days, date))
                (meters / METERS_PER_KM).toFloat().takeIf { it > 0f }
            }
            TrendMetric.Calories -> {
                val liveCalories = if (date == today) live?.totalCalories else liveDays.calories[date]
                val stats = snapshot.days[date]
                when {
                    date == today && liveCalories != null -> liveCalories.toFloat()
                    stats != null -> maxOf((stats.activeCalories + (stats.restingKcalPerDay ?: 0)), liveCalories ?: 0).toFloat()
                    else -> liveCalories?.toFloat()
                }
            }
            TrendMetric.Intensity -> listOfNotNull(snapshot.days[date]?.intensityMinutes, liveDays.intensity(date)).maxOrNull()?.toFloat()
            TrendMetric.Respiration -> snapshot.days[date]?.respirationSamples?.map { it.second }?.average()?.takeIf { !it.isNaN() }?.toFloat()
            TrendMetric.PulseOx -> snapshot.days[date]?.pulseOxSamples?.map { it.second }?.average()?.takeIf { !it.isNaN() }?.toFloat()
            TrendMetric.Weight -> weightByDate[date]?.toFloat()
            TrendMetric.Hydration -> log.waterOn(date).takeIf { it > 0 }?.toFloat()
            TrendMetric.Vo2Max -> null
        }
        val thisWeek = (WEEK - 1 downTo 0).map { value(today.minusDays(it.toLong())) }
        val lastWeek = (2 * WEEK - 1 downTo WEEK).mapNotNull { value(today.minusDays(it.toLong())) }
        val values = thisWeek.map { it ?: 0f }
        val present = thisWeek.indices.filter { thisWeek[it] != null }
        val best = (if (metric.higherIsBetter) present.maxByOrNull { values[it] } else present.minByOrNull { values[it] }) ?: 0
        val worst = (if (metric.higherIsBetter) present.minByOrNull { values[it] } else present.maxByOrNull { values[it] }) ?: 0
        val average = thisWeek.filterNotNull().average().takeIf { !it.isNaN() }?.toFloat() ?: 0f
        val previous = lastWeek.average().takeIf { !it.isNaN() && it > 0 }
        // The metrics the watch samples through the day also get each day's lowest, highest and mean reading.
        fun range(date: LocalDate): app.pulse.core.model.DayRange? {
            val day = snapshot.days[date]
            val readings = when (metric) {
                TrendMetric.HeartRate -> if (date == today) withLive(day?.heartRateSamples, connection.liveHeartRateSamples) else day?.heartRateSamples
                TrendMetric.Respiration -> day?.respirationSamples
                TrendMetric.PulseOx -> day?.pulseOxSamples
                TrendMetric.Stress -> if (date == today) withLive(day?.stressSamples, connection.liveStressSamples) else day?.stressSamples
                else -> null
            }?.map { it.second }?.filter { it > 0 && (metric != TrendMetric.HeartRate || it <= MAX_PLAUSIBLE_HEART_RATE) }.orEmpty()
            if (readings.isEmpty()) return null
            return app.pulse.core.model.DayRange(readings.min(), readings.max(), readings.average().roundToInt())
        }
        val sampled = metric in SAMPLED_METRICS
        MetricTrend(
            ranges = if (sampled) (WEEK - 1 downTo 0).map { range(today.minusDays(it.toLong())) } else emptyList(),
            previousRanges = if (sampled) (2 * WEEK - 1 downTo WEEK).map { range(today.minusDays(it.toLong())) } else emptyList(),
            metric = metric,
            values = values,
            average = average,
            bestIndex = best,
            worstIndex = worst,
            goalReachedDays = when (metric) {
                TrendMetric.Steps -> thisWeek.indices.count { index ->
                    val date = today.minusDays((WEEK - 1 - index).toLong())
                    (thisWeek[index] ?: 0f) >= (stepSeries.goalOn(date) ?: metric.goal?.toInt() ?: Int.MAX_VALUE)
                }
                else -> metric.goal?.let { goal -> thisWeek.count { (it ?: 0f) >= goal } } ?: 0
            },
            changeVersusLastWeekPercent = previous?.let { ((average / it - 1) * PERCENT).roundToInt() } ?: 0,
        )
    }

    override fun observeStressToday(): Flow<StressDay> = combine(library.snapshot, connection.liveFigures) { snapshot, live ->
        val zone = ZoneId.systemDefault()
        val today = LocalDate.now()
        val readings = withLive(snapshot.days[today]?.stressSamples, connection.liveStressSamples).toMutableList()
        // The newest reading the watch pushed may not be in a file yet.
        val liveLevel = live.stress
        if (liveLevel != null && live.updatedAtMillis > 0) {
            val seconds = live.updatedAtMillis / MILLIS_PER_SECOND
            if (Instant.ofEpochSecond(seconds).atZone(zone).toLocalDate() == today && readings.none { it.first >= seconds - STRESS_INTERVAL_SECONDS }) {
                readings += seconds to liveLevel
            }
        }
        val samples = readings.map { (seconds, level) ->
            StressSample(Instant.ofEpochSecond(seconds).atZone(zone).toLocalTime().toSecondOfDay() / SECONDS_PER_MINUTE, level)
        }
        // The watch takes a reading about every three minutes, so each reading stands for that long.
        val perBand = samples.groupingBy { StressDay.band(it.level) }.eachCount().mapValues { it.value * STRESS_INTERVAL_MINUTES }
        StressDay(
            samples = samples,
            restMinutes = perBand[StressBand.Rest] ?: 0,
            lowMinutes = perBand[StressBand.Low] ?: 0,
            mediumMinutes = perBand[StressBand.Medium] ?: 0,
            highMinutes = perBand[StressBand.High] ?: 0,
        )
    }

    override fun observeToday(): Flow<TodayDetail> = combine(
        library.snapshot, connection.liveFigures, bodyLog.log, importedFitness.profile, importedSteps.series,
        importedResting.points, importedWorkouts.records,
    ) { values ->
        val snapshot = values[0] as LibrarySnapshot
        val liveFigures = values[1] as LiveFigures
        val log = values[2] as BodyLog
        val fitness = values[3] as FitnessProfile
        val stepSeries = values[4] as StepsSeries
        @Suppress("UNCHECKED_CAST")
        val restingPoints = values[5] as List<RestingHeartRatePoint>
        @Suppress("UNCHECKED_CAST")
        val importedRecords = values[6] as List<ImportedWorkoutRecord>
        val zone = ZoneId.systemDefault()
        val today = LocalDate.now()
        val stats = snapshot.days[today]
        val live = liveFigures.takeIf {
            it.updatedAtMillis > 0 && Instant.ofEpochMilli(it.updatedAtMillis).atZone(zone).toLocalDate() == today
        }
        fun minute(seconds: Long) = Instant.ofEpochSecond(seconds).atZone(zone).toLocalTime().toSecondOfDay() / SECONDS_PER_MINUTE
        val heartReadings = withLive(stats?.heartRateSamples, connection.liveHeartRateSamples)
        val heart = heartReadings.map { DaySample(minute(it.first), it.second) }.toMutableList()
        val liveHeartRate = live?.heartRate
        if (live != null && liveHeartRate != null) heart += DaySample(minute(live.updatedAtMillis / MILLIS_PER_SECOND), liveHeartRate)
        // The files may be behind the watch's running count; the steps they miss go into the current hour.
        val hours = stats?.hourlySteps.orEmpty().ifEmpty { List(HOURS_PER_DAY) { 0 } }.toMutableList()
        val steps = maxOf(stats?.steps ?: 0, stepSeries.daily()[today] ?: 0, live?.steps ?: 0)
        val missing = steps - hours.sum()
        if (missing > 0 && stats != null) hours[LocalTime.now().hour] += missing
        val secondsToday = LocalTime.now().toSecondOfDay()
        // The highest heart rate seen in a workout or in the day's readings sets the zones, as the original's default does.
        val maxHeartRate = (
            snapshot.activities.mapNotNull { it.maxHeartRate } +
                snapshot.days.values.mapNotNull { day -> day.heartRateSamples.maxOfOrNull { it.second } }
            ).filter { it in MIN_PLAUSIBLE_MAX_HEART_RATE..MAX_PLAUSIBLE_HEART_RATE }.maxOrNull()
        val weekStart = today.with(java.time.DayOfWeek.MONDAY)
        val weekWorkouts = snapshot.activities.filter {
            !Instant.ofEpochSecond(it.startEpochSeconds).atZone(zone).toLocalDate().isBefore(weekStart)
        }
        // The past: resting rate by day (the export's, overridden by what the watch measured) and the rate in every workout
        // from the watch's files and the export (an exported workout the watch also recorded counts once).
        val restingByDate = restingPoints.associate { LocalDate.parse(it.date) to it.bpm }.toMutableMap()
        snapshot.days.forEach { (date, day) -> day.restingHeartRate?.let { restingByDate[date] = it } }
        val watchRuns = snapshot.activities.mapNotNull { activity ->
            val average = activity.averageHeartRate ?: return@mapNotNull null
            val peak = activity.maxHeartRate ?: return@mapNotNull null
            WorkoutHeartRate(
                java.time.LocalDateTime.ofInstant(Instant.ofEpochSecond(activity.startEpochSeconds), zone),
                activity.name ?: "Workout", average, peak, activity.timerSeconds / SECONDS_PER_MINUTE,
            )
        }
        val exportedRuns = importedRecords.mapNotNull { record ->
            val average = record.averageHeartRate ?: return@mapNotNull null
            val peak = record.maxHeartRate ?: return@mapNotNull null
            val started = java.time.LocalDateTime.parse(record.startedAtIso)
            if (watchRuns.any { kotlin.math.abs(java.time.Duration.between(it.startedAt, started).seconds) < SAME_WORKOUT_SECONDS }) return@mapNotNull null
            WorkoutHeartRate(started, GarminCsvParser.englishTitle(record.title), average, peak, record.durationSeconds / SECONDS_PER_MINUTE)
        }
        val heartHistory = app.pulse.core.model.HeartRateHistory(
            resting = restingByDate.toSortedMap().map { app.pulse.core.model.RestingPoint(it.key, it.value) },
            workouts = (watchRuns + exportedRuns).sortedBy { it.startedAt },
        )
        val liveTotalCalories = live?.totalCalories
        TodayDetail(
            heartRateHistory = heartHistory,
            heartRate = heart,
            restingHeartRate = stats?.restingHeartRate,
            respiration = stats?.respirationSamples.orEmpty().map { DaySample(minute(it.first), it.second) },
            pulseOx = stats?.pulseOxSamples.orEmpty().map { DaySample(minute(it.first), it.second) },
            hourlySteps = if (stats != null) hours else emptyList(),
            steps = steps,
            stepsGoal = live?.stepGoal?.takeIf { it > 0 } ?: stepSeries.goalOn(today) ?: DEFAULT_STEPS,
            activeCalories = live?.activeCalories ?: stats?.activeCalories ?: 0,
            restingCalories = liveTotalCalories?.let { total -> (total - (live?.activeCalories ?: stats?.activeCalories ?: 0)).coerceAtLeast(0) }
                ?: stats?.restingKcalPerDay?.let { it * secondsToday / SECONDS_PER_DAY } ?: 0,
            moderateMinutes = live?.moderateMinutes ?: stats?.moderateMinutes ?: 0,
            vigorousMinutes = live?.vigorousMinutes ?: stats?.vigorousMinutes ?: 0,
            intensityWeek = maxOf(
                generateSequence(today.with(java.time.DayOfWeek.MONDAY)) { it.plusDays(1) }.takeWhile { !it.isAfter(today) }
                    .sumOf { snapshot.days[it]?.intensityMinutes ?: 0 },
                live?.intensityWeek ?: 0,
            ),
            intensityGoal = live?.intensityGoal?.takeIf { it > 0 } ?: DEFAULT_INTENSITY_GOAL,
            vo2Max = fitness.vo2Max?.roundToInt(),
            weights = log.weights.map { WeightPoint(LocalDate.parse(it.atIso.substringBefore('T')), it.kg) },
            hydrationMl = log.waterOn(today),
            distanceKm = maxOf(stats?.distanceMeters ?: 0.0, steps * strideMeters(snapshot.days, today)) / METERS_PER_KM,
            heartRateZoneMinutes = heartRateZoneMinutes(heartReadings, maxHeartRate),
            maxHeartRate = maxHeartRate,
            weekWorkoutAverageHeartRate = weekWorkouts.mapNotNull { a -> a.averageHeartRate?.let { it to a.timerSeconds.coerceAtLeast(1) } }
                .takeIf { it.isNotEmpty() }?.let { pairs -> (pairs.sumOf { it.first.toLong() * it.second } / pairs.sumOf { it.second.toLong() }).toInt() },
            weekWorkoutMaxHeartRate = weekWorkouts.mapNotNull { it.maxHeartRate }.maxOrNull(),
            floorsClimbed = live?.floorsClimbed ?: 0,
            floorsDescended = live?.floorsDescended ?: 0,
            floorsGoal = live?.floorsGoal?.takeIf { it > 0 } ?: DEFAULT_TODAY_FLOORS_GOAL,
        )
    }

    override fun observeBodyBatteryToday(): Flow<BodyBatteryDay> = combine(library.snapshot, connection.liveFigures) { snapshot, live ->
        val zone = ZoneId.systemDefault()
        val today = LocalDate.now()
        val readings = snapshot.days[today]?.batterySamples.orEmpty().toMutableList()
        // The readings the watch pushed through the day fill what no closed file has covered yet.
        val lastInFile = readings.maxOfOrNull { it.first } ?: 0L
        readings += connection.liveBatterySamples.filter { it.first > lastInFile }
        val liveLevel = live.bodyBattery
        if (liveLevel != null && live.updatedAtMillis > 0) {
            val seconds = live.updatedAtMillis / MILLIS_PER_SECOND
            if (Instant.ofEpochSecond(seconds).atZone(zone).toLocalDate() == today && readings.none { it.first >= seconds - STRESS_INTERVAL_SECONDS }) {
                readings += seconds to liveLevel
            }
        }
        BodyBatteryDay(
            readings.map { (seconds, level) ->
                BatterySample(Instant.ofEpochSecond(seconds).atZone(zone).toLocalTime().toSecondOfDay() / SECONDS_PER_MINUTE, level)
            },
        )
    }

    private companion object {
        const val WEEK = 7
        const val PERCENT = 100
        const val MILLIS_PER_SECOND = 1_000L
        const val METERS_PER_KM = 1_000.0
        const val MAX_PLAUSIBLE_HEART_RATE = 250
        const val DEFAULT_TODAY_FLOORS_GOAL = 10
        const val SAME_WORKOUT_SECONDS = 600L
        val SAMPLED_METRICS = setOf(TrendMetric.HeartRate, TrendMetric.Respiration, TrendMetric.PulseOx, TrendMetric.Stress)
        const val HOURS_PER_DAY = 24
        const val SECONDS_PER_DAY = 86_400
        const val DEFAULT_STEPS = 10_000
        const val DEFAULT_INTENSITY_GOAL = 150
        const val SECONDS_PER_MINUTE = 60
        const val STRESS_INTERVAL_MINUTES = 3
        const val STRESS_INTERVAL_SECONDS = 180L
    }
}

internal class FitRecordsRepository @Inject constructor(
    private val library: FitLibrary,
    private val importedSteps: ImportedStepsStore,
    private val importedFloors: ImportedFloorsStore,
    private val importedWorkouts: ImportedWorkoutStore,
) : RecordsRepository {

    override fun observeRecords(): Flow<List<PersonalRecord>> =
        combine(library.snapshot, importedSteps.series, importedFloors.series, importedWorkouts.records) {
                snapshot, stepSeries, floorSeries, historic ->
        val zone = ZoneId.systemDefault()
        fun ParsedActivity.date(): LocalDate = Instant.ofEpochSecond(startEpochSeconds).atZone(zone).toLocalDate()
        val runs = snapshot.activities.filter { it.sport == SPORT_RUNNING }
        val rides = snapshot.activities.filter { it.sport == SPORT_CYCLING }

        fun ImportedWorkoutRecord.day(): LocalDate = LocalDate.parse(startedAtIso.substringBefore('T'))
        val historicRuns = historic.filter { it.type == "Run" }
        // Treadmill distance is estimated by the belt, so it never counts towards a race-distance record.
        val outdoorRuns = historicRuns.filter { !GarminCsvParser.englishTitle(it.title).contains("Treadmill", ignoreCase = true) }
        val historicRides = historic.filter { it.type == "Ride" }

        /** Exact when the activity has per-second distance; otherwise the run's average pace over a longer run. */
        fun fastest(kind: RecordKind, meters: Int): PersonalRecord {
            val exact = runs.mapNotNull { run -> bestTime(run.records, meters)?.let { run.date() to it } }
            val averaged = outdoorRuns.filter { (it.distanceMeters ?: 0) >= meters }
                .map { it.day() to (it.durationSeconds.toDouble() * meters / it.distanceMeters!!).roundToInt() }
            val best = (exact + averaged).minByOrNull { it.second }
            return PersonalRecord(kind, RecordSport.Running, seconds = best?.second, date = best?.first)
        }

        val longestRun = (runs.map { it.date() to it.distanceMeters.roundToInt() } +
            historicRuns.mapNotNull { r -> r.distanceMeters?.let { r.day() to it } }).maxByOrNull { it.second }
        val mostAscent = (
            snapshot.activities.filter { it.sport == SPORT_RUNNING || it.sport == SPORT_HIKING }.map { it.date() to it.ascentMeters } +
                historic.filter { it.type == "Run" || it.type == "Walk" }.mapNotNull { r -> r.ascentMeters?.let { r.day() to it } }
            ).maxByOrNull { it.second }
        val longestRide = (rides.map { it.date() to it.distanceMeters.roundToInt() } +
            historicRides.mapNotNull { r -> r.distanceMeters?.let { r.day() to it } }).maxByOrNull { it.second }
        val fastestRide = (rides.filter { it.timerSeconds > 0 }.map { it.date() to it.distanceMeters / it.timerSeconds } +
            historicRides.filter { (it.distanceMeters ?: 0) > 0 }.map { it.day() to it.distanceMeters!!.toDouble() / it.durationSeconds })
            .maxByOrNull { it.second }
        val bestStepsDay = snapshot.days.values.maxByOrNull { it.steps }?.takeIf { it.steps > 0 }
        val bestStepsWeek = snapshot.days.values.map { day ->
            day.date to (0 until DAYS_IN_WEEK).sumOf { snapshot.days[day.date.minusDays(it.toLong())]?.steps ?: 0 }
        }.maxByOrNull { it.second }?.takeIf { it.second > 0 }
        val importedWeek = stepSeries.points.takeIf { stepSeries.periodDays == IMPORTED_WEEK_DAYS }
            ?.maxByOrNull { it.value }?.let { LocalDate.parse(it.date) to it.value }
        val bestWeek = listOfNotNull(bestStepsWeek, importedWeek).maxByOrNull { it.second }
        val importedDay = stepSeries.points.takeIf { stepSeries.periodDays == 1 }
            ?.maxByOrNull { it.value }?.let { LocalDate.parse(it.date) to it.value }
        val bestFloorsDay = floorSeries.daily().maxByOrNull { it.value }?.takeIf { it.value > 0 }?.let { it.key to it.value }
        val bestDay = listOfNotNull(bestStepsDay?.let { it.date to it.steps }, importedDay).maxByOrNull { it.second }

        listOf(
            fastest(RecordKind.Fastest1K, 1_000),
            fastest(RecordKind.FastestMile, MILE_METERS),
            fastest(RecordKind.Fastest5K, 5_000),
            fastest(RecordKind.Fastest10K, 10_000),
            fastest(RecordKind.FastestHalf, HALF_METERS),
            fastest(RecordKind.FastestMarathon, MARATHON_METERS),
            PersonalRecord(RecordKind.LongestRun, RecordSport.Running, meters = longestRun?.second, date = longestRun?.first),
            PersonalRecord(RecordKind.MostAscent, RecordSport.Running, meters = mostAscent?.second?.takeIf { it > 0 }, date = mostAscent?.first),
            PersonalRecord(RecordKind.LongestRide, RecordSport.Cycling, meters = longestRide?.second, date = longestRide?.first),
            PersonalRecord(
                RecordKind.FastestAverageSpeed,
                RecordSport.Cycling,
                count = fastestRide?.let { (it.second * MPS_TO_KMH).roundToInt() },
                date = fastestRide?.first,
            ),
            PersonalRecord(RecordKind.HeaviestLift, RecordSport.Strength),
            PersonalRecord(RecordKind.MostRepsSession, RecordSport.Strength),
            PersonalRecord(RecordKind.MostStepsDay, RecordSport.Walking, count = bestDay?.second, date = bestDay?.first),
            PersonalRecord(RecordKind.MostStepsWeek, RecordSport.Walking, count = bestWeek?.second, date = bestWeek?.first),
            PersonalRecord(
                RecordKind.MostFloorsDay,
                RecordSport.Walking,
                count = bestFloorsDay?.second,
                date = bestFloorsDay?.first,
            ),
        )
    }

    /** Shortest elapsed time over any stretch of [meters], using a sliding window on the recorded distance. */
    private fun bestTime(records: List<ActivityRecord>, meters: Int): Int? {
        val samples = records.filter { it.distanceMeters != null }
        if (samples.size < 2 || (samples.last().distanceMeters ?: 0.0) < meters) return null
        var best = Long.MAX_VALUE
        var start = 0
        for (end in samples.indices) {
            while (start < end && samples[end].distanceMeters!! - samples[start + 1].distanceMeters!! >= meters) start++
            if (samples[end].distanceMeters!! - samples[start].distanceMeters!! >= meters) {
                best = minOf(best, samples[end].epochSeconds - samples[start].epochSeconds)
            }
        }
        return best.takeIf { it != Long.MAX_VALUE }?.toInt()
    }

    private companion object {
        const val SPORT_RUNNING = 1
        const val SPORT_CYCLING = 2
        const val SPORT_HIKING = 17
        const val IMPORTED_WEEK_DAYS = 7
        const val MILE_METERS = 1_609
        const val HALF_METERS = 21_098
        const val MARATHON_METERS = 42_195
        const val DAYS_IN_WEEK = 7
        const val MPS_TO_KMH = 3.6
    }
}

private const val STRIDE_WINDOW_DAYS = 14
private const val MIN_STRIDE_STEPS = 1_000
private const val DEFAULT_STRIDE_METERS = 0.75
private const val MIN_PLAUSIBLE_MAX_HEART_RATE = 100
private const val LONGEST_READING_GAP_SECONDS = 120
private const val LAST_READING_SECONDS = 60
private const val SECONDS_IN_MINUTE = 60
private val ZONE_FLOORS = doubleArrayOf(0.5, 0.6, 0.7, 0.8, 0.9)

/** Distance per step over the last two weeks of complete days before [day], which carries the watch's own calibration. */
internal fun strideMeters(days: Map<LocalDate, DayStats>, day: LocalDate): Double {
    val recent = (1..STRIDE_WINDOW_DAYS).mapNotNull { days[day.minusDays(it.toLong())] }.filter { it.steps >= MIN_STRIDE_STEPS }
    val steps = recent.sumOf { it.steps }
    return if (steps > 0) recent.sumOf { it.distanceMeters } / steps else DEFAULT_STRIDE_METERS
}

/**
 * Minutes spent below zone 1 and in each of the five zones (shares of the maximum heart rate: 50, 60, 70, 80 and 90 percent,
 * the original's default split). Each reading stands for the time until the next one, at most two minutes.
 */
internal fun heartRateZoneMinutes(readings: List<Pair<Long, Int>>, maxHeartRate: Int?): List<Int> {
    if (maxHeartRate == null || readings.isEmpty()) return emptyList()
    val seconds = DoubleArray(ZONE_FLOORS.size + 1)
    val ordered = readings.sortedBy { it.first }
    ordered.forEachIndexed { index, reading ->
        val next = ordered.getOrNull(index + 1)
        val span = if (next == null) LAST_READING_SECONDS else (next.first - reading.first).toInt().coerceIn(0, LONGEST_READING_GAP_SECONDS)
        val share = reading.second / maxHeartRate.toDouble()
        seconds[ZONE_FLOORS.count { share >= it }] += span.toDouble()
    }
    return seconds.map { (it / SECONDS_IN_MINUTE).roundToInt() }
}

/** The day's readings from the watch's files, followed by those the live link kept after the files' last one. */
internal fun withLive(fromFiles: List<Pair<Long, Int>>?, live: List<Pair<Long, Int>>): List<Pair<Long, Int>> {
    val files = fromFiles.orEmpty()
    val last = files.maxOfOrNull { it.first } ?: 0L
    return files + live.filter { it.first > last }
}
