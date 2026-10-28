package app.pulse.sync

import android.app.Notification
import android.Manifest
import android.content.ContentUris
import android.content.pm.PackageManager
import android.os.Build
import android.provider.MediaStore
import kotlinx.coroutines.delay
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.drawable.Icon
import androidx.core.graphics.drawable.toBitmap
import java.io.ByteArrayOutputStream
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import android.util.Log
import app.pulse.core.model.ActionKind
import app.pulse.core.model.NotificationActionBridge
import app.pulse.core.model.NotificationActionInfo
import app.pulse.core.model.NotificationKind
import app.pulse.core.model.PhoneNotification
import dagger.hilt.android.EntryPointAccessors
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/** Hands the phone's notifications to the watch. Android only runs this once the user grants notification access. */
internal class PulseNotificationListener : NotificationListenerService() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    private val entry by lazy { EntryPointAccessors.fromApplication(applicationContext, SyncEntryPoint::class.java) }

    override fun onNotificationPosted(sbn: StatusBarNotification) {
        // Media players repost their notification every second or so while playing; logging each one buried everything else.
        if (sbn.notification.category != Notification.CATEGORY_TRANSPORT) {
            Log.d(
                TAG,
                "Listener saw a notification from ${sbn.packageName}: flags=${sbn.notification.flags} " +
                    "category=${sbn.notification.category} timeout=${sbn.notification.timeoutAfter} group=${sbn.notification.group}",
            )
            logExtras(sbn)
        }
        if (!worthForwarding(sbn)) return
        val notification = toPhoneNotification(sbn) ?: return
        scope.launch {
            val preferences = entry.preferences().preferences.first()
            if (preferences.forwardNotifications && notification.packageName !in preferences.blockedNotificationApps) {
                entry.notifications().post(notification)
                // Chat apps save a received photo moments after the notification; send it along when it shows up.
                if (notification.kind == NotificationKind.Message) {
                    findChatPhoto(sbn.packageName, sbn.postTime)?.let { photo ->
                        entry.notifications().post(notification.copy(images = notification.images + encode(photo, MAX_IMAGE_PX)))
                    }
                }
            }
        }
    }

    /**
     * The newest image the chat app [packageName] has saved since a few seconds before [postedAt]. Android's photo
     * library records which app added each image, so no other app's pictures are looked at. Needs the photo permission.
     */
    private suspend fun findChatPhoto(packageName: String, postedAt: Long): Bitmap? {
        val permission = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) Manifest.permission.READ_MEDIA_IMAGES else Manifest.permission.READ_EXTERNAL_STORAGE
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q || checkSelfPermission(permission) != PackageManager.PERMISSION_GRANTED) return null
        val since = postedAt / MILLIS_PER_SECOND - PHOTO_SLACK_SECONDS
        repeat(PHOTO_POLLS) {
            newestImage(packageName, since)?.let { return it }
            delay(PHOTO_POLL_MS)
        }
        return null
    }

    @androidx.annotation.RequiresApi(Build.VERSION_CODES.Q)
    private fun newestImage(packageName: String, since: Long): Bitmap? = runCatching {
        val collection = MediaStore.Images.Media.EXTERNAL_CONTENT_URI
        contentResolver.query(
            collection,
            arrayOf(MediaStore.Images.Media._ID),
            "${MediaStore.MediaColumns.OWNER_PACKAGE_NAME} = ? AND ${MediaStore.MediaColumns.DATE_ADDED} >= ?",
            arrayOf(packageName, since.toString()),
            "${MediaStore.MediaColumns.DATE_ADDED} DESC",
        )?.use { cursor ->
            if (!cursor.moveToFirst()) return@use null
            val uri = ContentUris.withAppendedId(collection, cursor.getLong(0))
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
            val sample = generateSequence(1) { it * 2 }.first { bounds.outWidth / it <= PHOTO_DECODE_PX && bounds.outHeight / it <= PHOTO_DECODE_PX }
            contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = sample }) }
        }
    }.getOrNull()

    override fun onNotificationRemoved(sbn: StatusBarNotification) {
        scope.launch { entry.notifications().remove(sbn.key.hashCode()) }
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }

    /** Debug aid: which pictures a notification really carries (large icon, big picture, message image links). */
    private fun logExtras(sbn: StatusBarNotification) {
        val extras = sbn.notification.extras
        val messages = extras.getParcelableArray(Notification.EXTRA_MESSAGES)?.mapNotNull { it as? android.os.Bundle }.orEmpty()
        val messageKeys = messages.lastOrNull()?.let { bundle ->
            bundle.keySet().joinToString { key -> "$key=${bundle.get(key)?.javaClass?.simpleName}" } +
                " type=${bundle.getString("type")} uri=${bundle.get("uri")} text=${bundle.getCharSequence("text")} " +
                "inner=${bundle.getBundle("extras")?.keySet()}"
        }
        Log.d(
            TAG,
            "Extras of ${sbn.packageName}: keys=${extras.keySet()} picture=${extras.containsKey(Notification.EXTRA_PICTURE)} " +
                "pictureIcon=${extras.containsKey(Notification.EXTRA_PICTURE_ICON)} largeIcon=${sbn.notification.getLargeIcon() != null} " +
                "wearable=${extras.getBundle("android.wearable.EXTENSIONS")?.keySet()} lastMessage=[$messageKeys]",
        )
    }

    /** Skips what would only be noise on a wrist: ongoing items, group summaries, progress bars, our own. */
    private fun worthForwarding(sbn: StatusBarNotification): Boolean {
        if (sbn.packageName == packageName) return false
        val n = sbn.notification
        if (n.flags and (Notification.FLAG_ONGOING_EVENT or Notification.FLAG_GROUP_SUMMARY) != 0) return false
        // Notifications that remove themselves within seconds are confirmations like "Deleted - Undo"; messaging apps
        // also set an expiry, but a long one (days), so only short ones are skipped.
        if (n.timeoutAfter in 1..MAX_EPHEMERAL_MS) return false
        Log.d(TAG, "Notification from ${sbn.packageName}: category=${n.category} channel=${n.channelId} timeout=${n.timeoutAfter}")
        return n.category !in IGNORED_CATEGORIES
    }

    private fun toPhoneNotification(sbn: StatusBarNotification): PhoneNotification? {
        val extras = sbn.notification.extras
        var title = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString().orEmpty()
        var text = (extras.getCharSequence(Notification.EXTRA_BIG_TEXT) ?: extras.getCharSequence(Notification.EXTRA_TEXT))?.toString().orEmpty()
        if (text.isBlank()) {
            // Messaging apps (Telegram, WhatsApp...) may carry only a conversation: use its newest message.
            val latest = extras.getParcelableArray(Notification.EXTRA_MESSAGES)?.lastOrNull() as? android.os.Bundle
            text = latest?.getCharSequence("text")?.toString().orEmpty()
            if (title.isBlank()) title = latest?.getCharSequence("sender")?.toString().orEmpty()
        }
        if (title.isBlank() && text.isBlank()) {
            Log.d(TAG, "Skipping ${sbn.packageName}: no title or text")
            return null
        }
        val appName = runCatching {
            packageManager.getApplicationLabel(packageManager.getApplicationInfo(sbn.packageName, PackageManager.GET_META_DATA)).toString()
        }.getOrDefault(sbn.packageName)
        val kind = when (sbn.notification.category) {
            Notification.CATEGORY_CALL -> NotificationKind.Call
            Notification.CATEGORY_MESSAGE -> NotificationKind.Message
            Notification.CATEGORY_EMAIL -> NotificationKind.Email
            Notification.CATEGORY_EVENT, Notification.CATEGORY_REMINDER, Notification.CATEGORY_ALARM -> NotificationKind.Event
            else -> NotificationKind.Message
        }
        val actions = plainActions(sbn)
        return PhoneNotification(
            id = sbn.key.hashCode(),
            packageName = sbn.packageName,
            appName = appName,
            title = title,
            text = text,
            postedAtMillis = sbn.postTime,
            kind = kind,
            positiveLabel = actions.getOrNull(0)?.title?.toString(),
            negativeLabel = actions.getOrNull(1)?.title?.toString(),
            images = runCatching { imagesOf(sbn) }.getOrDefault(emptyList()),
            actions = sbn.notification.actions.orEmpty().mapIndexedNotNull { index, action ->
                if (action.actionIntent == null || action.title.isNullOrBlank()) return@mapIndexedNotNull null
                NotificationActionInfo(
                    id = index,
                    title = action.title.toString(),
                    requiresInput = action.remoteInputs.orEmpty().any { it.allowFreeFormInput },
                    kind = kindOf(action.semanticAction),
                )
            },
            conversationId = sbn.notification.shortcutId,
        )
    }

    private fun kindOf(semantic: Int): ActionKind = when (semantic) {
        Notification.Action.SEMANTIC_ACTION_DELETE,
        Notification.Action.SEMANTIC_ACTION_ARCHIVE,
        Notification.Action.SEMANTIC_ACTION_MUTE,
        Notification.Action.SEMANTIC_ACTION_THUMBS_DOWN,
        -> ActionKind.Negative
        Notification.Action.SEMANTIC_ACTION_MARK_AS_READ,
        Notification.Action.SEMANTIC_ACTION_REPLY,
        Notification.Action.SEMANTIC_ACTION_CALL,
        Notification.Action.SEMANTIC_ACTION_THUMBS_UP,
        Notification.Action.SEMANTIC_ACTION_UNMUTE,
        -> ActionKind.Positive
        else -> ActionKind.Neutral
    }

    /**
     * The pictures the watch may show with the notification: a real photo only (a big picture, or the picture attached
     * to the newest message). Avatars and logos are left out on purpose: the watch puts every picture below the text
     * and makes it tappable, which is wrong for an avatar.
     */
    @Suppress("DEPRECATION")
    private fun imagesOf(sbn: StatusBarNotification): List<ByteArray> {
        val extras = sbn.notification.extras
        val photo = (extras.get("android.largeIcon.big") as? Icon)?.let(::bitmapOf)
            ?: (extras.get(Notification.EXTRA_PICTURE_ICON) as? Icon)?.let(::bitmapOf)
            ?: extras.get(Notification.EXTRA_PICTURE) as? Bitmap
            ?: messageImage(extras)
        return listOfNotNull(photo?.let { encode(it, MAX_IMAGE_PX) })
    }

    /**
     * The watch draws every picture on a black frame, so a round avatar with transparent corners looks like a circle
     * in a black box. Transparent corners are filled with the picture's own average colour instead.
     */
    private fun encode(bitmap: Bitmap, maxPx: Float): ByteArray {
        val scale = minOf(1f, maxPx / maxOf(bitmap.width, bitmap.height).toFloat())
        val scaled = if (scale < 1f) {
            Bitmap.createScaledBitmap(bitmap, (bitmap.width * scale).toInt().coerceAtLeast(1), (bitmap.height * scale).toInt().coerceAtLeast(1), true)
        } else {
            bitmap
        }
        val flat = if (scaled.hasAlpha()) flatten(scaled) else scaled
        return ByteArrayOutputStream().also { flat.compress(Bitmap.CompressFormat.JPEG, JPEG_QUALITY, it) }.toByteArray()
    }

    private fun flatten(bitmap: Bitmap): Bitmap {
        var red = 0L
        var green = 0L
        var blue = 0L
        var count = 0L
        for (y in 0 until bitmap.height step SAMPLE_STEP) {
            for (x in 0 until bitmap.width step SAMPLE_STEP) {
                val pixel = bitmap.getPixel(x, y)
                if (android.graphics.Color.alpha(pixel) > OPAQUE_ALPHA) {
                    red += android.graphics.Color.red(pixel)
                    green += android.graphics.Color.green(pixel)
                    blue += android.graphics.Color.blue(pixel)
                    count++
                }
            }
        }
        val background = if (count == 0L) android.graphics.Color.DKGRAY else android.graphics.Color.rgb((red / count).toInt(), (green / count).toInt(), (blue / count).toInt())
        val result = Bitmap.createBitmap(bitmap.width, bitmap.height, Bitmap.Config.ARGB_8888)
        android.graphics.Canvas(result).also {
            it.drawColor(background)
            it.drawBitmap(bitmap, 0f, 0f, null)
        }
        return result
    }

    /** The photo a chat app attaches to its newest message as a content link (type image/..., uri). */
    @Suppress("DEPRECATION")
    private fun messageImage(extras: android.os.Bundle): Bitmap? {
        val latest = extras.getParcelableArray(Notification.EXTRA_MESSAGES)?.lastOrNull() as? android.os.Bundle ?: return null
        val uri = latest.get("uri") as? android.net.Uri ?: return null
        val type = latest.getString("type").orEmpty()
        if (!type.startsWith("image/")) return null
        return runCatching { contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it) } }
            .onFailure { Log.d(TAG, "Could not open the message image: ${it.javaClass.simpleName}") }
            .getOrNull()
    }

    private fun bitmapOf(icon: Icon): Bitmap? = runCatching { icon.loadDrawable(this)?.toBitmap(MAX_IMAGE_PX.toInt(), MAX_IMAGE_PX.toInt()) }.getOrNull()

    /** The notification's buttons that need no typing (Archive, Mark as read, Delete...); replies are left out. */
    private fun plainActions(sbn: StatusBarNotification): List<Notification.Action> =
        sbn.notification.actions.orEmpty().filter { it.remoteInputs.isNullOrEmpty() && it.actionIntent != null }

    override fun onListenerConnected() {
        Log.d(TAG, "Notification listener connected")
        NotificationActionBridge.handler = { id, positive -> perform(id, positive) }
        NotificationActionBridge.androidActionHandler = { id, actionId, text -> performAction(id, actionId, text) }
        // Android starts this service by itself (also after a reboot), so it is a good moment to bring the watch link up.
        scope.launch {
            val preferences = entry.preferences().preferences.first()
            if (preferences.forwardNotifications || preferences.autoSync) applyLiveLink(applicationContext, true)
        }
    }

    override fun onListenerDisconnected() {
        NotificationActionBridge.handler = null
        NotificationActionBridge.androidActionHandler = null
    }

    /** Fires action [actionId] of the notification; a typed [text] goes in as the reply of its input field. */
    private fun performAction(id: Int, actionId: Int, text: String?) {
        val sbn = activeNotifications?.firstOrNull { it.key.hashCode() == id } ?: return
        val action = sbn.notification.actions?.getOrNull(actionId) ?: return
        val intent = android.content.Intent()
        val inputs = action.remoteInputs
        if (text != null && !inputs.isNullOrEmpty()) {
            val results = android.os.Bundle().apply { inputs.forEach { putCharSequence(it.resultKey, text) } }
            android.app.RemoteInput.addResultsToIntent(inputs, intent, results)
        }
        runCatching { action.actionIntent.send(this, 0, intent) }
            .onFailure { Log.d(TAG, "Action $actionId failed: ${it.javaClass.simpleName}") }
    }

    /** Runs the chosen action of the notification the watch is showing. */
    private fun perform(id: Int, positive: Boolean) {
        val sbn = activeNotifications?.firstOrNull { it.key.hashCode() == id } ?: return
        val action = plainActions(sbn).getOrNull(if (positive) 0 else 1) ?: return
        runCatching { action.actionIntent.send() }
    }

    private companion object {
        const val TAG = "PulseWatch"
        const val MAX_EPHEMERAL_MS = 60_000L
        const val MAX_IMAGE_PX = 320f
        const val MILLIS_PER_SECOND = 1_000L
        const val PHOTO_SLACK_SECONDS = 5L
        const val PHOTO_POLLS = 12
        const val PHOTO_POLL_MS = 1_500L
        const val PHOTO_DECODE_PX = 1_024
        const val SAMPLE_STEP = 3
        const val OPAQUE_ALPHA = 200
        const val JPEG_QUALITY = 85
        val IGNORED_CATEGORIES = setOf(
            Notification.CATEGORY_PROGRESS,
            Notification.CATEGORY_TRANSPORT,
            Notification.CATEGORY_SERVICE,
            Notification.CATEGORY_SYSTEM,
            Notification.CATEGORY_STATUS,
        )
    }
}
