package app.pulse.core.watch.notify

import android.util.Log
import app.pulse.core.model.NotificationActionBridge
import app.pulse.core.watch.protocol.PbMessage
import app.pulse.core.watch.protocol.PbWriter

/**
 * The quick replies the watch offers on a notification or a call. The watch asks the phone for them over the
 * SmsNotification service (field 16 of the Smart envelope); this answers with a fixed English set.
 */
internal object CannedReplies {
    private const val TAG = "PulseWatch"
    private const val SMS_NOTIFICATION_SERVICE = 16
    private const val SEND_REQUEST = 1
    private const val SEND_RESPONSE = 2
    private const val RECEIVER_NUMBER = 1
    private const val MESSAGE_TEXT = 2
    private const val STATUS_GENERIC_ERROR = 1
    private const val CANNED_LIST_REQUEST = 4
    private const val CANNED_LIST_RESPONSE = 5
    private const val REQUESTED_TYPES = 1
    private const val STATUS_SUCCESS = 0
    private const val TYPE_PHONE_CALL = 0
    private const val TYPE_MESSAGE = 1

    private fun sendAnswer(number: String?, text: String?): ByteArray {
        val sent = !number.isNullOrBlank() && !text.isNullOrBlank() && NotificationActionBridge.smsSender?.invoke(number, text) == true
        Log.d(TAG, "The watch asked to send a text: ${if (sent) "sent" else "not sent"}")
        return PbWriter().message(SMS_NOTIFICATION_SERVICE) {
            message(SEND_RESPONSE) { int(1, if (sent) STATUS_SUCCESS else STATUS_GENERIC_ERROR) }
        }.toByteArray()
    }

    private val callReplies = listOf(
        "Can't talk now. What's up?",
        "I'll call you back.",
        "I'll call you later.",
        "Can't talk now. Call me later?",
    )
    private val messageReplies = listOf(
        "Yes",
        "No",
        "OK",
        "Thanks",
        "On my way",
        "Can't talk now, I'll get back to you",
        "Call me later",
        "I'm busy right now",
    )

    /**
     * The answer to a canned-list request or a request to send a text, or null when [message] is something else.
     * Sending follows the original app: with a number and a message the text goes out and the answer is success,
     * otherwise a generic error.
     */
    fun answerFor(message: ByteArray): ByteArray? {
        val service = PbMessage.parse(message).message(SMS_NOTIFICATION_SERVICE) ?: return null
        service.message(SEND_REQUEST)?.let { return sendAnswer(it.string(RECEIVER_NUMBER), it.string(MESSAGE_TEXT)) }
        val request = service.message(CANNED_LIST_REQUEST) ?: return null
        val wanted = request.longs(REQUESTED_TYPES).map { it.toInt() }.ifEmpty { listOf(TYPE_PHONE_CALL, TYPE_MESSAGE) }
        return PbWriter().message(SMS_NOTIFICATION_SERVICE) {
            message(CANNED_LIST_RESPONSE) {
                int(1, STATUS_SUCCESS)
                wanted.forEach { type ->
                    val replies = if (type == TYPE_PHONE_CALL) callReplies else messageReplies
                    message(2) {
                        int(1, type)
                        replies.forEach { string(2, it) }
                    }
                }
            }
        }.toByteArray()
    }
}
