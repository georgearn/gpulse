package app.pulse.core.model

/** One entry of the phone's calendar as the watch shows it; times are seconds since 1970. */
data class CalendarEventData(
    val title: String,
    val location: String,
    val description: String,
    val organizer: String,
    val startSeconds: Long,
    val endSeconds: Long,
    val allDay: Boolean,
)
