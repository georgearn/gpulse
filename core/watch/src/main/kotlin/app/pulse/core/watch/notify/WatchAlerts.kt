package app.pulse.core.watch.notify

import android.util.Log
import app.pulse.core.model.DistanceCalibrationPrompt
import app.pulse.core.model.NotificationActionBridge
import app.pulse.core.watch.protocol.PbMessage

/**
 * Alerts the watch raises on its own (limited UI service, field 86 of the Smart envelope): goals reached, fitness age
 * or VO2 max changed, and so on. Each carries a type and a number. The original app shows a notification for them; here
 * the number is passed on so the figures the watch works out can be kept.
 */
internal object WatchAlerts {
    private const val TAG = "PulseWatch"
    private const val LIMITED_UI_SERVICE = 86
    private const val DEVICE_STATUS_SERVICE = 8
    private const val BATTERY_CHANGED = 1
    private const val BATTERY_STATUS = 1
    private const val ALERT_NOTIFICATION = 1
    private const val DISTANCE_CALIBRATION = 12
    private const val DISTANCE_CALIBRATION_CANCEL = 13
    private const val DISTANCE_CALIBRATION_CANCEL_LEGACY = 11
    private const val PROMPT_ID = 1
    private const val PROMPT_INITIAL = 2
    private const val PROMPT_DISTANCE = 3
    private const val PROMPT_SPORT = 4
    private const val SPORT_ID = 1
    private const val SPORT_SUB = 2
    private const val TYPE = 1
    private const val DATA = 2

    /** True when [message] was an alert (and has been handled); alerts need no answer. */
    fun handle(message: ByteArray): Boolean {
        val envelope = PbMessage.parse(message)
        // The watch reports its battery level changing (device status service, field 8): low, very low, full, back to normal.
        envelope.message(DEVICE_STATUS_SERVICE)?.message(BATTERY_CHANGED)?.let { change ->
            val status = change.int(BATTERY_STATUS) ?: return true
            Log.d(TAG, "Watch battery status: $status")
            NotificationActionBridge.deviceBattery?.invoke(status)
            return true
        }
        val service = envelope.message(LIMITED_UI_SERVICE) ?: return false
        // After a treadmill workout the watch asks for the distance the treadmill showed, to adjust its stride.
        service.message(DISTANCE_CALIBRATION)?.let { request ->
            val prompt = DistanceCalibrationPrompt(
                id = request.int(PROMPT_ID) ?: return true,
                initial = (request.int(PROMPT_INITIAL) ?: 0) != 0,
                measuredMeters = request.int(PROMPT_DISTANCE) ?: return true,
                sport = request.message(PROMPT_SPORT)?.int(SPORT_ID) ?: 0,
                subSport = request.message(PROMPT_SPORT)?.int(SPORT_SUB) ?: 0,
            )
            Log.d(TAG, "Watch asks to calibrate distance: $prompt")
            NotificationActionBridge.distanceCalibration?.invoke(prompt)
            return true
        }
        if (service.bytes(DISTANCE_CALIBRATION_CANCEL) != null || service.bytes(DISTANCE_CALIBRATION_CANCEL_LEGACY) != null) {
            Log.d(TAG, "Watch withdrew its distance calibration request")
            NotificationActionBridge.distanceCalibrationCancelled?.invoke()
            return true
        }
        val alert = service.message(ALERT_NOTIFICATION) ?: return false
        val type = alert.int(TYPE) ?: 0
        val data = alert.int(DATA) ?: 0
        Log.d(TAG, "Watch alert: type $type, data $data")
        NotificationActionBridge.watchAlert?.invoke(type, data)
        return true
    }
}
