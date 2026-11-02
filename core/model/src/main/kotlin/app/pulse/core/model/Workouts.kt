package app.pulse.core.model

import java.time.LocalDateTime

/** The kinds of workout the app groups Garmin's activity types into; each can be switched on or off in setup. */
enum class SportGroup { Running, Cycling, Walking, Swimming, Strength, Cardio, Other }

data class ActivitySplitBest(val distanceMeters: Int, val seconds: Double)

/** One activity from Garmin's activity list. A figure the activity does not have is null. */
data class Activity(
    val id: Long,
    val name: String,
    val typeKey: String,
    val sport: SportGroup,
    val startedAt: LocalDateTime,
    val durationSeconds: Double,
    val movingSeconds: Double?,
    val distanceMeters: Double?,
    val averageSpeed: Double?,
    val maxSpeed: Double?,
    val averageHeartRate: Int?,
    val maxHeartRate: Int?,
    val calories: Int?,
    val steps: Int?,
    val elevationGain: Double?,
    val elevationLoss: Double?,
    val averageCadence: Double?,
    val maxCadence: Double?,
    val averagePower: Double?,
    val maxPower: Double?,
    val normalizedPower: Double?,
    val strideLengthCm: Double?,
    val groundContactMs: Double?,
    val verticalOscillationCm: Double?,
    val verticalRatio: Double?,
    val aerobicEffect: Double?,
    val anaerobicEffect: Double?,
    val trainingEffectLabel: String?,
    val trainingLoad: Double?,
    val bodyBatteryChange: Int?,
    val lapCount: Int?,
    val locationName: String?,
    val isPersonalRecord: Boolean,
    val isManual: Boolean,
    /** Seconds spent in heart rate zones 1 to 5; empty when Garmin reports none. */
    val heartRateZoneSeconds: List<Double>,
    val bestSplits: List<ActivitySplitBest>,
    val strokes: Int?,
) {
    val averagePaceSecondsPerKm: Int?
        get() = averageSpeed?.takeIf { it > 0 }?.let { (1000.0 / it).toInt() }
}

data class ActivitySplit(
    val type: String,
    val distanceMeters: Double,
    val durationSeconds: Double,
    val averageSpeed: Double?,
    val averageHeartRate: Int?,
    val maxHeartRate: Int?,
    val averageCadence: Double?,
    val averagePower: Double?,
    val splitCount: Int,
)

/** The extra detail Garmin gives for one activity; the summary figures themselves are the [Activity]. */
data class ActivityDetail(
    val activity: Activity,
    val minHeartRate: Int?,
    val splits: List<ActivitySplit>,
    val workoutNote: String?,
)
