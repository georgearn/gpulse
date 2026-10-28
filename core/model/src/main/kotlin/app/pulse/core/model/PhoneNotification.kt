package app.pulse.core.model

enum class NotificationKind { Message, Email, Call, Event, Other }

enum class ActionKind { Neutral, Positive, Negative }

/** One button of a phone notification as the watch lists it; [id] is its position among the notification's actions. */
data class NotificationActionInfo(val id: Int, val title: String, val requiresInput: Boolean, val kind: ActionKind)

/** A notification on the phone that should appear on the watch. */
data class PhoneNotification(
    val id: Int,
    val packageName: String,
    val appName: String,
    val title: String,
    val text: String,
    val postedAtMillis: Long,
    val kind: NotificationKind,
    /** Titles of the notification's first two actions (like "Archive" or "Mark as read"), shown as buttons on the watch. */
    val positiveLabel: String? = null,
    val negativeLabel: String? = null,
    /**
     * JPEGs the watch may ask for by index: the sender's avatar first when there is one, then the photos sent in the
     * message.
     */
    val images: List<ByteArray> = emptyList(),
    /** Every button the notification offers, including replies that take typed text. */
    val actions: List<NotificationActionInfo> = emptyList(),
    /** Identifies the chat, so the watch can group messages from the same conversation. */
    val conversationId: String? = null,
)
