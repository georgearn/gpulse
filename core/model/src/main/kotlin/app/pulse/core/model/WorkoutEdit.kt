package app.pulse.core.model

import java.time.LocalDateTime

/**
 * What the user changed about a workout, like the original's Edit Activity: the name, type, start time, duration,
 * distance, calories and a note. The watch's own record is left as it is; these values are shown instead.
 */
data class WorkoutEdit(
    val title: String,
    val type: WorkoutType,
    val startedAt: LocalDateTime,
    val durationSeconds: Int,
    val distanceMeters: Int?,
    val calories: Int?,
    val note: String,
)
