package app.pulse.core.model

import java.time.LocalDateTime

enum class WorkoutType { Run, Ride, Strength, Walk, Cardio, Hike, Swim, Yoga, Hiit, Rowing, Elliptical, Other }

enum class TrainingEffectLabel { Recovery, Maintaining, Improving, HighlyImproving }

data class Workout(
    val id: String,
    val type: WorkoutType,
    val title: String,
    val startedAt: LocalDateTime,
    val durationSeconds: Int,
    val distanceMeters: Int?,
    val aerobicEffect: Double,
    val anaerobicEffect: Double,
    val load: Int,
    val effect: TrainingEffectLabel,
    val isManual: Boolean = false,
    val note: String = "",
    /** True when the user changed the name, time, distance or other details after the watch recorded it. */
    val edited: Boolean = false,
)
