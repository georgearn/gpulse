package app.pulse.core.model

/** What the watch sent when it asked for a treadmill distance: the request [id] to answer, and the distance it measured. */
data class DistanceCalibrationPrompt(
    val id: Int,
    val initial: Boolean,
    val measuredMeters: Int,
    val sport: Int,
    val subSport: Int,
)
