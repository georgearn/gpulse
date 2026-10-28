package app.pulse.core.model

enum class WatchFileKind { Course, Workout }

data class WatchFile(
    val id: String,
    val name: String,
    val kind: WatchFileKind,
    val format: String,
    val sizeBytes: Long,
)

data class SuggestedWorkout(val id: String, val title: String, val description: String)
