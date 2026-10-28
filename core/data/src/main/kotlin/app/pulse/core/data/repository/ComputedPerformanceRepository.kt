package app.pulse.core.data.repository

import app.pulse.core.data.library.FitLibrary
import app.pulse.core.model.DailySummary
import app.pulse.core.model.FitnessAgeFactor
import app.pulse.core.model.FitnessAgeFactorKind
import app.pulse.core.model.LactateThreshold
import app.pulse.core.model.PerformanceSnapshot
import app.pulse.core.model.RaceDistance
import app.pulse.core.model.RacePrediction
import app.pulse.core.model.TrainingStatus
import app.pulse.core.model.Vo2Max
import app.pulse.core.model.Workout
import app.pulse.core.model.WorkoutType
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import javax.inject.Inject
import kotlin.math.pow
import kotlin.math.roundToInt

/**
 * Performance figures worked out on the phone. Garmin computes the originals on its servers, so these are
 * estimates built from your own runs (Riegel race scaling), your max heart rate, and the VO2 max and fitness
 * age taken from a Garmin export.
 */
internal class ComputedPerformanceRepository @Inject constructor(
    private val workouts: WorkoutRepository,
    private val daily: DailyMetricsRepository,
    private val fitness: ImportedFitnessStore,
    private val imported: ImportedWorkoutStore,
    private val library: FitLibrary,
    private val importedResting: ImportedRestingHeartRateStore,
) : PerformanceRepository {

    override fun observeSnapshot(): Flow<PerformanceSnapshot?> =
        combine(workouts.observeWorkouts(), daily.observeToday(), fitness.profile, imported.records, library.snapshot) {
                all, today, profile, importedRecords, snapshot ->
            val importedRhr = importedResting.points.value
            val runs = all.filter { it.type == WorkoutType.Run && it.distanceMeters != null }
            val maxHr = (importedRecords.mapNotNull { it.maxHeartRate } + snapshot.activities.mapNotNull { it.maxHeartRate }).maxOrNull()
            val hasData = runs.isNotEmpty() || profile.vo2Max != null || profile.fitnessAge.isNotEmpty()
            val restingHistory = HashMap<LocalDate, Int>().also { byDate ->
                importedRhr.forEach { point -> runCatching { LocalDate.parse(point.date) }.getOrNull()?.let { byDate[it] = point.bpm } }
                snapshot.days.forEach { (date, stats) -> stats.restingHeartRate?.let { byDate[date] = it } }
            }
            if (hasData) build(all, runs, today, profile, maxHr, restingHistory) else null
        }

    private fun build(all: List<Workout>, runs: List<Workout>, today: DailySummary, profile: FitnessProfile, maxHr: Int?, restingHistory: Map<LocalDate, Int>): PerformanceSnapshot {
        val now = LocalDate.now()
        val recentRuns = runs.filter { !it.startedAt.toLocalDate().isBefore(now.minusDays(RECENT_DAYS)) }
        val earlierRuns = runs.filter {
            val date = it.startedAt.toLocalDate()
            !date.isBefore(now.minusDays(RECENT_DAYS * 2)) && date.isBefore(now.minusDays(PREVIOUS_CUTOFF_DAYS))
        }
        val best = bestEffort(recentRuns)
        val previous = bestEffort(earlierRuns)
        val vo2 = profile.vo2Max
        val thresholdPace = best?.let { pace(it, THRESHOLD_SECONDS) }
        val previousPace = previous?.let { pace(it, THRESHOLD_SECONDS) }
        val rhr = today.restingHeartRate.takeIf { it > 0 }
        val hardMinutes = all.filter { it.aerobicEffect >= HARD_EFFECT && daysAgo(it) < WEEK }.sumOf { it.durationSeconds } / SECONDS_PER_MINUTE
        return PerformanceSnapshot(
            trainingStatus = status(all),
            readiness = today.readiness,
            hrvMilliseconds = 0,
            weeklyLoad = all.filter { daysAgo(it) < WEEK }.sumOf { it.load },
            fitnessAge = FitnessAgeEstimator.estimate(profile.fitnessAge, restingHistory),
            actualAge = 0,
            fitnessAgeFactors = listOfNotNull(
                vo2?.let { FitnessAgeFactor(FitnessAgeFactorKind.Vo2Max, it, (it / VO2_EXCELLENT).toFloat().coerceIn(MIN_SCORE, 1f)) },
                rhr?.let {
                    FitnessAgeFactor(FitnessAgeFactorKind.RestingHeartRate, it.toDouble(), ((RHR_POOR - it) / RHR_RANGE).toFloat().coerceIn(MIN_SCORE, 1f))
                },
                FitnessAgeFactor(FitnessAgeFactorKind.HardMinutes, hardMinutes.toDouble(), (hardMinutes / HARD_GOAL).coerceIn(MIN_SCORE, 1f)),
            ),
            lactateThreshold = LactateThreshold(
                heartRate = maxHr?.let { (it * LT_HR_FRACTION).roundToInt() } ?: 0,
                percentOfMaxHeartRate = (LT_HR_FRACTION * PERCENT).roundToInt(),
                paceSecondsPerKm = thresholdPace?.roundToInt() ?: 0,
                paceHistory = monthlyThresholdPaces(runs),
                secondsFasterThanBefore = if (thresholdPace != null && previousPace != null) (previousPace - thresholdPace).roundToInt() else 0,
            ),
            vo2Max = Vo2Max(vo2?.roundToInt() ?: 0, vo2?.let { listOf(it.toFloat(), it.toFloat()) }.orEmpty()),
            racePredictions = best?.let { effort ->
                RaceDistance.entries.map { distance ->
                    val seconds = predict(effort, distance.meters)
                    val before = previous?.let { predict(it, distance.meters) }
                    RacePrediction(distance, seconds.roundToInt(), if (before != null) (seconds - before).roundToInt() else 0)
                }
            }.orEmpty(),
        )
    }

    /** Load this week compared with the average of the three weeks before it. */
    private fun status(all: List<Workout>): TrainingStatus {
        val thisWeek = all.filter { daysAgo(it) < WEEK }.sumOf { it.load }
        val before = all.filter { daysAgo(it) in WEEK until (PREVIOUS_WEEKS + 1) * WEEK }.sumOf { it.load } / PREVIOUS_WEEKS
        return when {
            before <= 0 -> if (thisWeek > 0) TrainingStatus.Productive else TrainingStatus.Recovery
            thisWeek > before * OVERREACH_RATIO -> TrainingStatus.Overreaching
            thisWeek > before * PRODUCTIVE_RATIO -> TrainingStatus.Productive
            thisWeek >= before * MAINTAIN_RATIO -> TrainingStatus.Maintaining
            else -> TrainingStatus.Recovery
        }
    }

    /** The run that implies the fastest 5 km, so a hard shorter run still counts. */
    private fun bestEffort(runs: List<Workout>): Effort? = runs
        .filter { (it.distanceMeters ?: 0) >= MIN_EFFORT_METERS && it.durationSeconds > 0 }
        .map { Effort(it.distanceMeters!!.toDouble(), it.durationSeconds.toDouble()) }
        .minByOrNull { predict(it, FIVE_K_METERS) }

    private fun monthlyThresholdPaces(runs: List<Workout>): List<Int> {
        val now = LocalDate.now()
        val series = (HISTORY_MONTHS - 1 downTo 0).mapNotNull { back ->
            val month = now.minusMonths(back.toLong())
            val effort = bestEffort(runs.filter { it.startedAt.year == month.year && it.startedAt.month == month.month })
            effort?.let { pace(it, THRESHOLD_SECONDS).roundToInt() }
        }
        return if (series.size >= 2) series else series + series
    }

    /** Time for [meters] given a recent effort: scale to a 5 km equivalent, then slow down faster over longer races. */
    private fun predict(effort: Effort, meters: Double): Double {
        val fiveK = effort.seconds * (FIVE_K_METERS / effort.meters).pow(RIEGEL_EXPONENT)
        if (meters <= FIVE_K_METERS) return fiveK * (meters / FIVE_K_METERS).pow(RIEGEL_EXPONENT)
        var time = fiveK
        var from = FIVE_K_METERS
        for ((limit, exponent) in LONG_RACE_SEGMENTS) {
            if (from >= meters) break
            val to = minOf(meters, limit)
            time *= (to / from).pow(exponent)
            from = to
        }
        return time
    }

    /** Pace (seconds per km) the same effort would hold over [seconds], found by bisecting on distance. */
    private fun pace(effort: Effort, seconds: Double): Double {
        var low = MIN_THRESHOLD_METERS
        var high = MAX_THRESHOLD_METERS
        repeat(BISECTION_STEPS) {
            val middle = (low + high) / 2
            if (predict(effort, middle) < seconds) low = middle else high = middle
        }
        return seconds / ((low + high) / 2) * METERS_PER_KM
    }

    private fun daysAgo(workout: Workout): Long = ChronoUnit.DAYS.between(workout.startedAt.toLocalDate(), LocalDate.now())

    private class Effort(val meters: Double, val seconds: Double)

    private val RaceDistance.meters: Double
        get() = when (this) {
            RaceDistance.FiveK -> FIVE_K_METERS
            RaceDistance.TenK -> 10_000.0
            RaceDistance.HalfMarathon -> 21_097.5
            RaceDistance.Marathon -> 42_195.0
        }

    private companion object {
        const val RECENT_DAYS = 90L
        const val PREVIOUS_CUTOFF_DAYS = 28L
        const val WEEK = 7L
        const val PREVIOUS_WEEKS = 3
        const val MIN_EFFORT_METERS = 3_000
        const val FIVE_K_METERS = 5_000.0
        const val METERS_PER_KM = 1_000.0
        const val THRESHOLD_SECONDS = 3_600.0
        const val RIEGEL_EXPONENT = 1.06
        const val MIN_THRESHOLD_METERS = 1_000.0
        const val MAX_THRESHOLD_METERS = 30_000.0
        const val BISECTION_STEPS = 40

        /** Exponents fitted to Garmin's own predictions for this athlete: 5K to 10K, to half, to marathon. */
        val LONG_RACE_SEGMENTS = listOf(10_000.0 to 1.10, 21_097.5 to 1.12, 42_195.0 to 1.19)
        const val LT_HR_FRACTION = 0.9
        const val PERCENT = 100
        const val HISTORY_MONTHS = 6
        const val OVERREACH_RATIO = 1.5
        const val PRODUCTIVE_RATIO = 1.1
        const val MAINTAIN_RATIO = 0.8
        const val HARD_EFFECT = 3.0
        const val HARD_GOAL = 150f
        const val SECONDS_PER_MINUTE = 60
        const val VO2_EXCELLENT = 60.0
        const val RHR_POOR = 80
        const val RHR_RANGE = 40.0
        const val MIN_SCORE = 0.05f
    }
}
