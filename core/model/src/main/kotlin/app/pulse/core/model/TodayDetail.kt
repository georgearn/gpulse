package app.pulse.core.model

/** One reading in a day: the minute of the day and its value. */
data class DaySample(val minuteOfDay: Int, val value: Int)

/** One weight entry, kept by date. */
data class WeightPoint(val date: java.time.LocalDate, val kg: Double)

/** A resting heart rate the watch measured (or the Garmin export holds) for one day. */
data class RestingPoint(val date: java.time.LocalDate, val bpm: Int)

/** Heart rate in one workout: its average and its peak, and how long it lasted. */
data class WorkoutHeartRate(
    val startedAt: java.time.LocalDateTime,
    val title: String,
    val averageBpm: Int,
    val maxBpm: Int,
    val minutes: Int,
)

/** Heart rate over the past: resting rate by day and the rates of the workouts, oldest first. */
data class HeartRateHistory(
    val resting: List<RestingPoint> = emptyList(),
    val workouts: List<WorkoutHeartRate> = emptyList(),
) {
    fun isNotEmpty(): Boolean = resting.isNotEmpty() || workouts.isNotEmpty()
}

/**
 * What the original's detail screens show for today besides the weekly bars: the day's curves for heart rate,
 * respiration and pulse ox, steps by hour, the calorie split, intensity minutes, VO2 max, weight and water.
 */
data class TodayDetail(
    val heartRate: List<DaySample> = emptyList(),
    val restingHeartRate: Int? = null,
    val respiration: List<DaySample> = emptyList(),
    val pulseOx: List<DaySample> = emptyList(),
    /** Steps in each hour of the day, 24 values, or empty when the watch gave no breakdown. */
    val hourlySteps: List<Int> = emptyList(),
    val steps: Int = 0,
    val stepsGoal: Int = 10_000,
    val activeCalories: Int = 0,
    val restingCalories: Int = 0,
    val moderateMinutes: Int = 0,
    val vigorousMinutes: Int = 0,
    val intensityWeek: Int = 0,
    val intensityGoal: Int = 150,
    val vo2Max: Int? = null,
    val weights: List<WeightPoint> = emptyList(),
    val hydrationMl: Int = 0,
    val hydrationGoalMl: Int = 2_500,
    val distanceKm: Double = 0.0,
    /** Minutes today below zone 1 and then in zones 1 to 5, as shares of the maximum heart rate; empty without readings. */
    val heartRateZoneMinutes: List<Int> = emptyList(),
    /** The highest heart rate seen in a workout or the day's readings, which sets the zones. */
    val maxHeartRate: Int? = null,
    /** Average and highest heart rate over this week's workouts. */
    val weekWorkoutAverageHeartRate: Int? = null,
    val weekWorkoutMaxHeartRate: Int? = null,
    val heartRateHistory: HeartRateHistory = HeartRateHistory(),
    val floorsClimbed: Int = 0,
    val floorsDescended: Int = 0,
    val floorsGoal: Int = 10,
)
