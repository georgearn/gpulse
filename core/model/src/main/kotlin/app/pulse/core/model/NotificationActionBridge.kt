package app.pulse.core.model

/**
 * Where the watch's "do this on the notification" requests go. The watch link and the app's listener service live in
 * different modules, so the listener registers itself here while it is connected.
 */
object NotificationActionBridge {
    @Volatile
    var handler: ((notificationId: Int, positive: Boolean) -> Unit)? = null

    /** Runs action [actionId] of a notification; [text] is the typed reply when the action takes input. */
    @Volatile
    var androidActionHandler: ((notificationId: Int, actionId: Int, text: String?) -> Unit)? = null

    /** The watch asked the phone to make itself noticed ("find my phone"): for this many seconds, or until [stopFindingPhone]. */
    @Volatile
    var findPhone: ((seconds: Int) -> Unit)? = null

    @Volatile
    var stopFindingPhone: (() -> Unit)? = null

    /**
     * Reads the phone's calendar for the watch: events that start between the two times (seconds since 1970), at most
     * the given number. Null when the calendar cannot be read (no permission).
     */
    @Volatile
    var calendarReader: ((startSeconds: Long, endSeconds: Long, maxEvents: Int) -> List<CalendarEventData>?)? = null

    /**
     * The watch raised an alert about a figure it works out itself (13 = fitness age changed, 14 = VO2 max changed) and
     * sent a number with it.
     */
    @Volatile
    var watchAlert: ((type: Int, data: Int) -> Unit)? = null

    /** The watch asks the user to confirm the distance of a treadmill workout so it can adjust its stride for later runs. */
    @Volatile
    var distanceCalibration: ((DistanceCalibrationPrompt) -> Unit)? = null

    /**
     * The watch's battery changed state: 1 normal, 2 low, 3 very low, 4 charging, 5 fully charged, 7 low with pulse ox
     * switched off. The original app turns these into one notification that each new state replaces.
     */
    @Volatile
    var deviceBattery: ((status: Int) -> Unit)? = null

    /** The watch withdrew its calibration request (the workout was dealt with on the watch). */
    @Volatile
    var distanceCalibrationCancelled: (() -> Unit)? = null

    /** Sends the user's treadmill distance back to the watch for request [id]; false when there is no live link. Set while linked. */
    @Volatile
    var sendDistanceCalibration: (suspend (id: Int, meters: Int) -> Boolean)? = null

    /** Sends a text message when the watch asks for one (a quick reply to a call or message); true when it was handed to the phone's SMS service. */
    @Volatile
    var smsSender: ((number: String, text: String) -> Boolean)? = null
}
