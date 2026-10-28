package app.pulse.core.model

import java.time.LocalDate

data class DailySummary(
    val date: LocalDate,
    val steps: Int,
    val stepsGoal: Int,
    val distanceKm: Double,
    val distanceGoalKm: Double,
    val floors: Int,
    val floorsGoal: Int,
    val restingHeartRate: Int,
    val restingHeartRateAverage: Int,
    val stress: Int,
    val calories: Int,
    val bodyBattery: Int,
    val bodyBatteryAtWake: Int,
    val readiness: Int,
    val fitnessAge: Int,
    val actualAge: Int,
    val respiration: Int? = null,
    val pulseOx: Int? = null,
    val weightKg: Double? = null,
    val weightChangeKg: Double? = null,
    val hydrationMl: Int = 0,
    val hydrationGoalMl: Int = 2_500,
    val vo2Max: Int? = null,
    /** Intensity minutes since Monday (vigorous counted double) against the usual weekly target. */
    val intensityMinutesWeek: Int = 0,
    val intensityGoal: Int = 150,
    /** Heart rate right now, while the watch is linked and sending it. */
    val heartRate: Int? = null,
) {
    val stepsLeft: Int get() = (stepsGoal - steps).coerceAtLeast(0)
    val floorsLeft: Int get() = (floorsGoal - floors).coerceAtLeast(0)
    val readinessLevel: ReadinessLevel
        get() = when {
            readiness >= 70 -> ReadinessLevel.High
            readiness >= 40 -> ReadinessLevel.Moderate
            else -> ReadinessLevel.Low
        }
}

enum class ReadinessLevel { Low, Moderate, High }
