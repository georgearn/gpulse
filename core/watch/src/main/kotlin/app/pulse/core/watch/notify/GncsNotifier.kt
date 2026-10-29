package app.pulse.core.watch.notify

import android.util.Log
import app.pulse.core.model.ActionKind
import app.pulse.core.model.NotificationActionBridge
import app.pulse.core.model.NotificationKind
import app.pulse.core.model.PhoneNotification
import app.pulse.core.watch.protocol.ByteReader
import app.pulse.core.watch.protocol.ByteWriter
import app.pulse.core.watch.sync.GfdiSession
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap

/** What the watch can ask of the phone about notifications. */
internal interface NotificationHost {
    suspend fun onSubscription(subscribe: Boolean)
    suspend fun onControl(payload: ByteArray)
}

/**
 * Garmin's notification service, modelled on Apple's ANCS: the phone announces a notification (a short event), the
 * watch asks for the attributes it wants to show, and the phone answers with them in numbered chunks.
 */
internal class GncsNotifier(private val session: GfdiSession) : NotificationHost {
    private val active = ConcurrentHashMap<Long, PhoneNotification>()
    private val sendLock = Mutex()

    private val media = NotificationMedia(session.transfers) { uid, index -> active[uid]?.images?.getOrNull(index) }

    init {
        session.notificationHost = this
        session.mediaHandler = media::answerFor
    }

    override suspend fun onSubscription(subscribe: Boolean) {
        Log.d(TAG, "Notification subscription: $subscribe")
    }

    suspend fun post(notification: PhoneNotification) {
        val uid = uidOf(notification.id)
        val event = if (active.put(uid, notification) != null) EVENT_MODIFIED else EVENT_ADDED
        val features = (if (notification.images.isNotEmpty()) FEATURE_HAS_MEDIA else 0) or
            (if (notification.actions.isNotEmpty()) FEATURE_HAS_ANDROID_ACTIONS else 0)
        announce(event, notification.kind, uid, flagsOf(notification), features)
    }

    /** Tells the watch which action buttons to offer, using the event flags of Apple's notification protocol. */
    private fun flagsOf(n: PhoneNotification): Int =
        (if (n.positiveLabel != null) FLAG_POSITIVE_ACTION else 0) or (if (n.negativeLabel != null) FLAG_NEGATIVE_ACTION else 0)

    suspend fun remove(id: Int) {
        val uid = uidOf(id)
        val removed = active.remove(uid) ?: return
        announce(EVENT_REMOVED, removed.kind, uid, 0, 0)
    }

    /** Nine bytes like the original: event, flags, category, count, notification id, and what the notification offers. */
    private suspend fun announce(event: Int, kind: NotificationKind, uid: Long, flags: Int, featureFlags: Int) {
        val payload = ByteWriter().u8(event).u8(flags).u8(categoryOf(kind)).u8(1).u32(uid).u8(featureFlags).toByteArray()
        sendLock.withLock { session.sendNotificationUpdate(payload) }
        Log.d(TAG, "Announced notification $uid (event $event)")
    }

    override suspend fun onControl(payload: ByteArray) {
        val reader = ByteReader(payload)
        when (val command = reader.u8()) {
            COMMAND_NOTIFICATION_ATTRIBUTES -> {
                val uid = reader.u32()
                val wanted = ArrayList<AttributeRequest>()
                while (reader.remaining > 0) {
                    val id = reader.u8()
                    wanted += when {
                        // Text attributes come with a two-byte length limit.
                        id in LIMITED_ATTRIBUTES && reader.remaining >= 2 -> AttributeRequest(id, maxLength = reader.u16())
                        // The action list asks for the longest title, how many actions, and whether the watch can take typed input.
                        id == ATTRIBUTE_ACTIONS && reader.remaining >= 3 ->
                            AttributeRequest(id, maxLength = reader.u8(), maxActions = reader.u8(), actionFlags = reader.u8())
                        else -> AttributeRequest(id)
                    }
                }
                val notification = active[uid] ?: return
                val body = ByteWriter().u8(COMMAND_NOTIFICATION_ATTRIBUTES).u32(uid)
                wanted.forEach { request -> attribute(body, request.id, valueOf(notification, request)) }
                sendLock.withLock { session.sendNotificationData(body.toByteArray()) }
            }
            COMMAND_PERFORM_ANDROID_ACTION -> {
                val uid = reader.u32()
                val actionId = reader.u8()
                val text = reader.nullTerminatedText()
                val notification = active[uid] ?: return
                Log.d(TAG, "Watch asked for action $actionId on notification $uid${if (text.isNullOrEmpty()) "" else " with a typed reply"}")
                NotificationActionBridge.androidActionHandler?.invoke(notification.id, actionId, text?.takeIf { it.isNotEmpty() })
            }
            COMMAND_APP_ATTRIBUTES -> {
                val app = StringBuilder()
                while (reader.remaining > 0) {
                    val b = reader.u8()
                    if (b == 0) break
                    app.append(b.toChar())
                }
                val name = active.values.firstOrNull { watchAppId(it.packageName) == app.toString() }?.appName ?: app.toString()
                val body = ByteWriter().u8(COMMAND_APP_ATTRIBUTES).bytes(app.toString().toByteArray()).u8(0)
                while (reader.remaining > 0) {
                    val id = reader.u8()
                    attribute(body, id, (if (id == APP_NAME) name else "").toByteArray(Charsets.UTF_8))
                }
                sendLock.withLock { session.sendNotificationData(body.toByteArray()) }
            }
            COMMAND_PERFORM_ACTION -> {
                val uid = reader.u32()
                val positive = reader.u8() == ACTION_POSITIVE
                val notification = active[uid] ?: return
                Log.d(TAG, "Watch asked for the ${if (positive) "positive" else "negative"} action on notification $uid")
                NotificationActionBridge.handler?.invoke(notification.id, positive)
            }
            else -> Log.d(TAG, "Ignoring notification command $command")
        }
    }

    private class AttributeRequest(val id: Int, val maxLength: Int = 0, val maxActions: Int = 0, val actionFlags: Int = 0)

    private fun attribute(body: ByteWriter, id: Int, bytes: ByteArray) {
        body.u8(id).u16(bytes.size).bytes(bytes)
    }

    private fun valueOf(n: PhoneNotification, request: AttributeRequest): ByteArray {
        if (request.id == ATTRIBUTE_ACTIONS) return actionsOf(n, request)
        val limit = request.maxLength
        val value = when (request.id) {
            ATTRIBUTE_APP_ID -> watchAppId(n.packageName)
            ATTRIBUTE_TITLE -> n.title
            ATTRIBUTE_SUBTITLE -> ""
            ATTRIBUTE_MESSAGE -> n.text
            ATTRIBUTE_MESSAGE_SIZE -> n.text.length.toString()
            ATTRIBUTE_DATE -> SimpleDateFormat("yyyyMMdd'T'HHmmss", Locale.US).format(Date(n.postedAtMillis))
            ATTRIBUTE_MEDIA_COUNT -> n.images.size.toString()
            ATTRIBUTE_POSITIVE_LABEL -> n.positiveLabel.orEmpty()
            ATTRIBUTE_NEGATIVE_LABEL -> n.negativeLabel.orEmpty()
            ATTRIBUTE_CONVERSATION_ID -> n.conversationId.orEmpty()
            else -> ""
        }
        return (if (limit in 1 until value.length) value.take(limit) else value).toByteArray(Charsets.UTF_8)
    }

    /**
     * The action list in the original's layout: a count, then for each action its position, its flags
     * (1 = takes typed input, 2 = positive, 4 = negative) and its title. Replies are only listed when the watch can type.
     */
    private fun actionsOf(n: PhoneNotification, request: AttributeRequest): ByteArray {
        val canType = request.actionFlags and WATCH_TAKES_INPUT != 0
        val listed = n.actions.filter { canType || !it.requiresInput }.take(request.maxActions.takeIf { it > 0 } ?: Int.MAX_VALUE)
        val out = ByteWriter().u8(listed.size)
        listed.forEach { action ->
            val flags = (if (action.requiresInput) ACTION_FLAG_INPUT else 0) or
                (if (action.kind == ActionKind.Positive) ACTION_FLAG_POSITIVE else 0) or
                (if (action.kind == ActionKind.Negative) ACTION_FLAG_NEGATIVE else 0)
            var title = action.title.toByteArray(Charsets.UTF_8)
            if (request.maxLength > 0 && title.size > request.maxLength) title = title.copyOf(request.maxLength)
            out.u8(action.id).u8(flags).u8(title.size).bytes(title)
        }
        return out.toByteArray()
    }

    /**
     * The watch picks an app's icon from built-in ones by package name. Builds of the same app distributed outside the
     * store use a different name, so they are announced under the store name to get the icon.
     */
    private fun watchAppId(packageName: String): String = APP_ID_ALIASES[packageName] ?: packageName

    private fun categoryOf(kind: NotificationKind): Int = when (kind) {
        NotificationKind.Call -> CATEGORY_INCOMING_CALL
        // The social category shows the people icon, which the user prefers to the text-message one.
        NotificationKind.Message -> CATEGORY_SOCIAL
        NotificationKind.Event -> CATEGORY_SCHEDULE
        NotificationKind.Email -> CATEGORY_EMAIL
        NotificationKind.Other -> CATEGORY_OTHER
    }

    private fun uidOf(id: Int): Long = id.toLong() and UID_MASK

    private companion object {
        const val TAG = "PulseWatch"
        const val EVENT_ADDED = 0
        const val EVENT_MODIFIED = 1
        const val EVENT_REMOVED = 2
        const val COMMAND_NOTIFICATION_ATTRIBUTES = 0
        const val COMMAND_APP_ATTRIBUTES = 1
        const val COMMAND_PERFORM_ACTION = 2
        const val ACTION_POSITIVE = 0
        const val FLAG_POSITIVE_ACTION = 8
        const val FLAG_NEGATIVE_ACTION = 16
        const val COMMAND_PERFORM_ANDROID_ACTION = 128
        const val ATTRIBUTE_CONVERSATION_ID = 129
        const val ATTRIBUTE_ACTIONS = 127
        const val ATTRIBUTE_PHONE_NUMBER = 126
        const val ATTRIBUTE_MEDIA_COUNT = 128
        const val FEATURE_HAS_MEDIA = 4
        const val FEATURE_HAS_ANDROID_ACTIONS = 2
        const val WATCH_TAKES_INPUT = 1
        const val ACTION_FLAG_INPUT = 1
        const val ACTION_FLAG_POSITIVE = 2
        const val ACTION_FLAG_NEGATIVE = 4
        const val ATTRIBUTE_POSITIVE_LABEL = 6
        const val ATTRIBUTE_NEGATIVE_LABEL = 7
        const val ATTRIBUTE_APP_ID = 0
        const val ATTRIBUTE_TITLE = 1
        const val ATTRIBUTE_SUBTITLE = 2
        const val ATTRIBUTE_MESSAGE = 3
        const val ATTRIBUTE_MESSAGE_SIZE = 4
        const val ATTRIBUTE_DATE = 5
        const val APP_NAME = 0
        const val CATEGORY_OTHER = 0
        const val CATEGORY_INCOMING_CALL = 1
        const val CATEGORY_SOCIAL = 4
        const val CATEGORY_SMS = 12
        const val CATEGORY_SCHEDULE = 5
        const val CATEGORY_EMAIL = 6
        const val UID_MASK = 0xFFFFFFFFL
        val APP_ID_ALIASES = mapOf(
            "org.telegram.messenger.web" to "org.telegram.messenger",
            "com.whatsapp.w4b" to "com.whatsapp",
        )
        val LIMITED_ATTRIBUTES = setOf(ATTRIBUTE_TITLE, ATTRIBUTE_SUBTITLE, ATTRIBUTE_MESSAGE, ATTRIBUTE_PHONE_NUMBER, ATTRIBUTE_CONVERSATION_ID)
    }
}
