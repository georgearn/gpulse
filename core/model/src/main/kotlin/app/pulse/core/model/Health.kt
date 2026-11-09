package app.pulse.core.model

import java.time.LocalDate

/** One day of the totals Garmin keeps for the account. A figure Garmin has not reported for the day is null. */
data class DaySummary(
    val date: LocalDate,
    val steps: Int? = null,
    val stepGoal: Int? = null,
    val distanceMeters: Double? = null,
    val floorsUp: Int? = null,
    val floorsGoal: Int? = null,
    val caloriesTotal: Int? = null,
    val caloriesActive: Int? = null,
    val caloriesResting: Int? = null,
    val restingHeartRate: Int? = null,
    val minHeartRate: Int? = null,
    val maxHeartRate: Int? = null,
    val moderateMinutes: Int? = null,
    val vigorousMinutes: Int? = null,
    val intensityGoal: Int? = null,
    val stressAverage: Int? = null,
    val stressMax: Int? = null,
    val stressQualifier: String? = null,
    /** Share of the day (0..1) spent resting, and at low, medium and high stress. */
    val stressRestShare: Double? = null,
    val stressLowShare: Double? = null,
    val stressMediumShare: Double? = null,
    val stressHighShare: Double? = null,
    /** Milliseconds of the day spent resting and at low, medium and high stress. */
    val stressRestMs: Long? = null,
    val stressLowMs: Long? = null,
    val stressMediumMs: Long? = null,
    val stressHighMs: Long? = null,
    val respirationAverage: Int? = null,
    val respirationMin: Int? = null,
    val respirationMax: Int? = null,
    val spo2Average: Int? = null,
    val spo2Min: Int? = null,
    val hydrationMl: Int? = null,
    val hydrationGoalMl: Int? = null,
    val floorsDown: Int? = null,
    /** Body battery: the day's highest and lowest charge, the latest reading, and what was gained and spent. */
    val bodyBatteryHigh: Int? = null,
    val bodyBatteryLow: Int? = null,
    val bodyBatteryLatest: Int? = null,
    val bodyBatteryCharged: Int? = null,
    val bodyBatteryDrained: Int? = null,
    /** How long the watch recorded the day, in seconds. */
    val wornSeconds: Int? = null,
) {
    /** Garmin counts vigorous minutes twice towards the weekly goal. */
    val intensityMinutes: Int? get() = if (moderateMinutes == null && vigorousMinutes == null) null else (moderateMinutes ?: 0) + 2 * (vigorousMinutes ?: 0)
}

data class SleepNight(
    val date: LocalDate,
    val startMillis: Long,
    val endMillis: Long,
    val totalSeconds: Int,
    val deepSeconds: Int?,
    val lightSeconds: Int?,
    val remSeconds: Int?,
    val awakeSeconds: Int?,
    val awakeCount: Int?,
    val averageHeartRate: Int?,
    val averageSpo2: Int?,
    val averageRespiration: Int?,
    val averageStress: Int?,
    /** The sleep the account's sleep need asks for, in minutes, when Garmin reports it. */
    val sleepNeedMinutes: Int?,
)

data class HrvNight(
    val date: LocalDate,
    val lastNightAverage: Int?,
    val weeklyAverage: Int?,
    val lastNightHigh: Int?,
    val baselineLow: Int?,
    val baselineHigh: Int?,
    val status: String?,
)

data class WeightEntry(
    val date: LocalDate,
    val timestampMillis: Long,
    val kg: Double,
    val bmi: Double?,
    val bodyFatPercent: Double?,
    val bodyWaterPercent: Double?,
    val muscleKg: Double?,
    val boneKg: Double?,
)

data class MealItem(val name: String, val meal: String?, val calories: Int?, val proteinG: Double?, val carbsG: Double?, val fatG: Double?)

data class NutritionDay(val date: LocalDate, val items: List<MealItem>) {
    val calories: Int get() = items.sumOf { it.calories ?: 0 }
}

/**
 * One thing fitness age is worked out from. [potentialAge] is what the fitness age would be with this factor at its
 * [target]; [priority] ranks the factors by how much they would gain you, 1 being the most.
 */
data class FitnessAgeFactor(
    val key: String,
    val value: Double?,
    val target: Double?,
    val potentialAge: Double?,
    val priority: Int? = null,
    val stale: Boolean = false,
)

data class FitnessAge(
    val date: LocalDate?,
    val fitnessAge: Double,
    val chronologicalAge: Int?,
    val achievableAge: Double?,
    val previousAge: Double?,
    val factors: List<FitnessAgeFactor>,
)

/** Heart rate zones: the lowest beat per minute of zones 1 to 5, plus the maximum. */
data class HeartRateZones(val floors: List<Int>, val maxHeartRate: Int?, val restingHeartRate: Int?, val lactateThreshold: Int?)

enum class MeasurementSystem { Metric, Imperial }

data class GarminProfile(val measurementSystem: MeasurementSystem, val timeZone: String?, val firstDayOfWeek: String?)
