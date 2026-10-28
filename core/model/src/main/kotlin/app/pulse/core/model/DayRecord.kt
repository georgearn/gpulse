package app.pulse.core.model

import java.time.LocalDate

data class DayRecord(
    val date: LocalDate,
    val steps: Int,
    val floors: Int,
    val stress: Int,
    val workoutIds: List<String>,
    /** The goal Garmin had set for that day; goals adapt to recent activity, so they differ day to day. */
    val stepsGoal: Int = 10_000,
    val floorsGoal: Int = 10,
)
