package app.pulse.core.model

data class GeoPoint(val latitude: Double, val longitude: Double)

data class ZoneTime(val zone: Int, val seconds: Int)

data class Lap(val index: Int, val paceSecondsPerKm: Int, val averageHeartRate: Int)

enum class DetailStatKind {
    BestPace, AverageCadence, MaxCadence, StrideLength, VerticalRatio, VerticalOscillation,
    GroundContactTime, AveragePower, MaxPower, BodyBatteryDrop, Descent, LapCount,
    NormalizedPower, AverageTemperature, GradeAdjustedPace,
}

/** One extra summary figure; [value] is in the unit the kind implies (seconds per km, steps per minute, metres...). */
data class DetailStat(val kind: DetailStatKind, val value: Double)

data class WorkoutDetail(
    val workout: Workout,
    val averageHeartRate: Int?,
    val ascentMeters: Int,
    val calories: Int?,
    val recoveryHours: Int,
    val loadVersusAveragePercent: Int,
    val heartRateSeries: List<Int>,
    val paceSeries: List<Int>,
    val zones: List<ZoneTime>,
    val laps: List<Lap>,
    val route: List<GeoPoint>,
    val extraStats: List<DetailStat> = emptyList(),
    /** Altitude in metres along the workout, for the elevation profile. */
    val altitudeSeries: List<Int> = emptyList(),
    /** True when the workout has a GPS track that can be exported. */
    val canExportGpx: Boolean = false,
) {
    val averagePaceSecondsPerKm: Int?
        get() = workout.distanceMeters?.takeIf { it > 0 }?.let { (workout.durationSeconds * 1_000L / it).toInt() }
}
