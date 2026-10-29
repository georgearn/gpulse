package app.pulse.core.model

import java.time.LocalDateTime

data class ManualWorkoutInput(
    val type: WorkoutType,
    val startedAt: LocalDateTime,
    val durationSeconds: Int,
    val distanceMeters: Int?,
    val averageHeartRate: Int?,
    val effort: Int,
    val notes: String,
) {
    val estimatedLoad: Int
        get() = (durationSeconds / SECONDS_PER_MINUTE.toFloat() * effort * LOAD_PER_EFFORT_MINUTE).toInt()

    private companion object {
        const val SECONDS_PER_MINUTE = 60
        const val LOAD_PER_EFFORT_MINUTE = 0.45f
    }
}
