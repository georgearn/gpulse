package app.pulse.core.watch.notify

import android.util.Log
import app.pulse.core.model.NotificationActionBridge
import app.pulse.core.watch.protocol.PbMessage
import app.pulse.core.watch.protocol.PbWriter

/**
 * The phone's calendar for the watch, as the original app does it. The watch asks for the events between two times,
 * says which details it wants and how long each text may be (calendar service, field 1 of the Smart envelope); the
 * answer is the status "OK" with the events in order. Times are seconds since 1970.
 */
internal object CalendarEvents {
    private const val TAG = "PulseWatch"
    private const val CALENDAR_SERVICE = 1
    private const val EVENTS_REQUEST = 1
    private const val EVENTS_RESPONSE = 2
    private const val STATUS_OK = 1

    // CalendarEventsRequest fields.
    private const val START = 1
    private const val END = 2
    private const val WANT_ORGANIZER = 3
    private const val WANT_TITLE = 4
    private const val WANT_LOCATION = 5
    private const val WANT_DESCRIPTION = 6
    private const val WANT_START = 7
    private const val WANT_END = 8
    private const val WANT_ALL_DAY = 9
    private const val MAX_ORGANIZER = 10
    private const val MAX_TITLE = 11
    private const val MAX_LOCATION = 12
    private const val MAX_DESCRIPTION = 13
    private const val MAX_EVENTS = 14
    private const val DEFAULT_MAX_EVENTS = 50

    // CalendarEvent fields.
    private const val EVENT_ORGANIZER = 1
    private const val EVENT_TITLE = 2
    private const val EVENT_LOCATION = 3
    private const val EVENT_DESCRIPTION = 4
    private const val EVENT_START = 5
    private const val EVENT_END = 6
    private const val EVENT_ALL_DAY = 7

    /** The answer to a calendar events request, or null when [message] is something else. */
    fun answerFor(message: ByteArray): ByteArray? {
        val request = PbMessage.parse(message).message(CALENDAR_SERVICE)?.message(EVENTS_REQUEST) ?: return null
        val start = request.long(START) ?: 0L
        val end = request.long(END) ?: 0L
        val max = request.int(MAX_EVENTS)?.takeIf { it > 0 } ?: DEFAULT_MAX_EVENTS
        val events = NotificationActionBridge.calendarReader?.invoke(start, end, max).orEmpty().take(max)
        Log.d(TAG, "The watch asked for calendar events (up to $max): ${events.size} found")

        fun wants(field: Int) = request.bool(field) == true
        fun limited(text: String, field: Int): String = request.int(field)?.takeIf { it > 0 }?.let { text.take(it) } ?: text
        return PbWriter().message(CALENDAR_SERVICE) {
            message(EVENTS_RESPONSE) {
                int(1, STATUS_OK)
                events.forEach { event ->
                    message(2) {
                        if (wants(WANT_ORGANIZER) && event.organizer.isNotEmpty()) string(EVENT_ORGANIZER, limited(event.organizer, MAX_ORGANIZER))
                        if (wants(WANT_TITLE)) string(EVENT_TITLE, limited(event.title, MAX_TITLE))
                        if (wants(WANT_LOCATION) && event.location.isNotEmpty()) string(EVENT_LOCATION, limited(event.location, MAX_LOCATION))
                        if (wants(WANT_DESCRIPTION) && event.description.isNotEmpty()) string(EVENT_DESCRIPTION, limited(event.description, MAX_DESCRIPTION))
                        if (wants(WANT_START)) uint(EVENT_START, event.startSeconds)
                        if (wants(WANT_END)) uint(EVENT_END, event.endSeconds)
                        if (wants(WANT_ALL_DAY)) bool(EVENT_ALL_DAY, event.allDay)
                    }
                }
            }
        }.toByteArray()
    }
}
