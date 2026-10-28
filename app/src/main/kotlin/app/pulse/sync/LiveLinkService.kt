package app.pulse.sync

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.Manifest
import android.bluetooth.BluetoothAdapter
import android.content.pm.PackageManager
import android.telephony.SmsManager
import android.provider.CalendarContract
import app.pulse.core.model.CalendarEventData
import app.pulse.core.model.NotificationActionBridge
import android.bluetooth.BluetoothDevice
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import app.pulse.BuildConfig
import app.pulse.R
import app.pulse.core.model.WeatherBridge
import dagger.hilt.android.EntryPointAccessors
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/** Foreground service that holds the live Bluetooth link to the watch while notification forwarding is on. */
internal class LiveLinkService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var link: Job? = null
    private val findPhone by lazy { FindPhoneAlarm(applicationContext, scope) }
    private val phoneMedia by lazy { PhoneMedia(applicationContext) }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        startInForeground()
        if (link?.isActive != true) {
            val entry = EntryPointAccessors.fromApplication(applicationContext, SyncEntryPoint::class.java)
            val weather = OpenWeatherClient(BuildConfig.OPENWEATHER_KEY)
            WeatherBridge.provider = { latitude, longitude ->
                weather.report(entry.preferences().preferences.first().weatherCity, latitude, longitude)
            }
            phoneMedia.start()
            NotificationActionBridge.smsSender = { number, text -> sendText(number, text) }
            NotificationActionBridge.calendarReader = { start, end, max -> readCalendar(start, end, max) }
            NotificationActionBridge.distanceCalibration = { prompt -> postCalibrationPrompt(prompt.id, prompt.measuredMeters) }
            NotificationActionBridge.distanceCalibrationCancelled = { CalibrationActivity.dismissNotifications(applicationContext) }
            NotificationActionBridge.findPhone = { seconds -> findPhone.start(seconds) }
            NotificationActionBridge.stopFindingPhone = { findPhone.stop() }
            link = scope.launch { entry.notifications().keepConnected() }
            scope.launch { announceConnectionChanges(entry) }
            scope.launch { announceNewActivities(entry) }
            NotificationActionBridge.deviceBattery = { status -> scope.launch { postDeviceBattery(entry, status) } }
        }
        return START_STICKY
    }

    /**
     * The events of the phone's calendar that fall between the two times, like the original app reads them (every
     * instance of every calendar, recurring events included), earliest first. Null without the calendar permission.
     */
    private fun readCalendar(startSeconds: Long, endSeconds: Long, max: Int): List<CalendarEventData>? {
        if (checkSelfPermission(Manifest.permission.READ_CALENDAR) != PackageManager.PERMISSION_GRANTED) return null
        if (endSeconds <= startSeconds) return emptyList()
        val columns = arrayOf(
            CalendarContract.Instances.TITLE,
            CalendarContract.Instances.BEGIN,
            CalendarContract.Instances.END,
            CalendarContract.Instances.ALL_DAY,
            CalendarContract.Instances.EVENT_LOCATION,
            CalendarContract.Instances.ORGANIZER,
            CalendarContract.Instances.DESCRIPTION,
        )
        val found = ArrayList<CalendarEventData>()
        try {
            CalendarContract.Instances.query(contentResolver, columns, startSeconds * MILLIS_PER_SECOND, endSeconds * MILLIS_PER_SECOND)?.use { cursor ->
                while (cursor.moveToNext() && found.size < MAX_CALENDAR_ROWS) {
                    found += CalendarEventData(
                        title = cursor.getString(0).orEmpty(),
                        startSeconds = cursor.getLong(1) / MILLIS_PER_SECOND,
                        endSeconds = cursor.getLong(2) / MILLIS_PER_SECOND,
                        allDay = cursor.getInt(3) == 1,
                        location = cursor.getString(4).orEmpty(),
                        organizer = cursor.getString(5).orEmpty(),
                        description = cursor.getString(6).orEmpty(),
                    )
                }
            }
        } catch (e: SecurityException) {
            return null
        }
        return found.sortedBy { it.startSeconds }.take(max)
    }

    /**
     * Sends the text the watch asked for (a quick reply to a call or a message), as the original app does: through the
     * phone's SMS service, split into parts when it is long. False when the permission was not given or the number is bad.
     */
    private fun sendText(number: String, text: String): Boolean {
        if (checkSelfPermission(Manifest.permission.SEND_SMS) != PackageManager.PERMISSION_GRANTED) {
            Log.d(TAG, "Cannot send the text the watch asked for: no SMS permission")
            return false
        }
        return try {
            val sms = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                getSystemService(SmsManager::class.java)
            } else {
                @Suppress("DEPRECATION")
                SmsManager.getDefault()
            }
            val parts = sms.divideMessage(text)
            if (parts.size > 1) sms.sendMultipartTextMessage(number, null, parts, null, null) else sms.sendTextMessage(number, null, text, null, null)
            true
        } catch (e: IllegalArgumentException) {
            false
        }
    }

    /** Tells the phone's user when the watch link is lost and when it is back, if they asked for it. */
    private suspend fun announceConnectionChanges(entry: SyncEntryPoint) {
        var everConnected = false
        entry.notifications().connected.distinctUntilChanged().collect { connected ->
            val enabled = entry.preferences().preferences.first().watchConnectionAlerts
            when {
                connected -> {
                    if (everConnected && enabled) postConnectionAlert(R.string.watch_reconnected)
                    everConnected = true
                }
                everConnected && enabled -> postConnectionAlert(R.string.watch_disconnected)
            }
        }
    }

    /** The clickable notification the original shows when the watch wants a treadmill distance; tapping it opens the calibration screen. */
    private fun postCalibrationPrompt(requestId: Int, measuredMeters: Int) {
        val manager = getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(
            NotificationChannel(ALERT_CHANNEL_ID, getString(R.string.watch_alert_channel), NotificationManager.IMPORTANCE_DEFAULT),
        )
        val open = android.app.PendingIntent.getActivity(
            this,
            requestId,
            CalibrationActivity.intent(this, requestId, measuredMeters),
            android.app.PendingIntent.FLAG_UPDATE_CURRENT or android.app.PendingIntent.FLAG_IMMUTABLE,
        )
        val notification = NotificationCompat.Builder(this, ALERT_CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_gpulse)
            .setContentTitle(getString(R.string.calibrate_title))
            .setContentText(getString(R.string.calibrate_message))
            .setStyle(NotificationCompat.BigTextStyle().bigText(getString(R.string.calibrate_message)))
            .setContentIntent(open)
            .setAutoCancel(true)
            .build()
        manager.notify(CalibrationActivity.NOTIFICATION_ID, notification)
    }

    /**
     * Tells the user when the watch hands over a workout it has just recorded. The original gets this as a push from
     * Garmin's servers once the activity is uploaded and opens the activity when tapped; with no server, the same
     * moment is when the activity file reaches the phone. The first run only learns what is already there.
     */
    private suspend fun announceNewActivities(entry: SyncEntryPoint) {
        val seenStore = getSharedPreferences(NEW_ACTIVITIES_PREFS, MODE_PRIVATE)
        entry.workouts().observeWorkouts().collect { workouts ->
            val recorded = workouts.mapNotNull { workout ->
                val start = workout.id.takeIf { it.startsWith(WATCH_WORKOUT_PREFIX) }?.removePrefix(WATCH_WORKOUT_PREFIX)?.toLongOrNull()
                if (workout.isManual || start == null) null else start to workout
            }
            val newest = recorded.maxOfOrNull { it.first } ?: return@collect
            val seen = seenStore.getLong(SEEN_KEY, NOTHING_SEEN)
            if (seen != NOTHING_SEEN) {
                recorded.filter { it.first > seen }.sortedBy { it.first }.forEach { (_, workout) -> postNewActivity(workout) }
            }
            if (newest > seen) seenStore.edit().putLong(SEEN_KEY, newest).apply()
        }
    }

    /**
     * The watch's battery alerts, as the original app's device status handler does them: low, very low, low with the
     * pulse ox switched off, and fully charged each replace one notification (the same id), and "normal" removes it.
     * Tapping a low-battery alert opens the watch's screen; the charged one just opens the app.
     */
    private suspend fun postDeviceBattery(entry: SyncEntryPoint, status: Int) {
        val manager = getSystemService(NotificationManager::class.java)
        if (status == BATTERY_NORMAL) {
            manager.cancel(BATTERY_NOTIFICATION_ID)
            return
        }
        val (title, text) = when (status) {
            BATTERY_LOW -> R.string.battery_low_title to R.string.battery_low_text
            BATTERY_CRITICAL -> R.string.battery_very_low_title to R.string.battery_very_low_text
            BATTERY_FULLY_CHARGED -> R.string.battery_charged_title to R.string.battery_charged_text
            BATTERY_LOW_PULSE_OX -> R.string.battery_low_title to R.string.battery_low_pulse_ox_text
            else -> return
        }
        val name = entry.watchRepository().observeStatus().first()?.name?.ifBlank { null } ?: getString(R.string.battery_watch_fallback)
        manager.createNotificationChannel(
            NotificationChannel(BATTERY_CHANNEL_ID, getString(R.string.battery_channel), NotificationManager.IMPORTANCE_DEFAULT),
        )
        val launch = Intent(packageManager.getLaunchIntentForPackage(packageName))
            .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        if (status != BATTERY_FULLY_CHARGED) launch.putExtra(app.pulse.EXTRA_OPEN_WATCH, true)
        val open = android.app.PendingIntent.getActivity(
            this,
            BATTERY_NOTIFICATION_ID,
            launch,
            android.app.PendingIntent.FLAG_UPDATE_CURRENT or android.app.PendingIntent.FLAG_IMMUTABLE,
        )
        val notification = NotificationCompat.Builder(this, BATTERY_CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_gpulse)
            .setContentTitle(getString(title))
            .setContentText(getString(text, name))
            .setStyle(NotificationCompat.BigTextStyle().bigText(getString(text, name)))
            .setContentIntent(open)
            .setAutoCancel(true)
            .build()
        manager.notify(BATTERY_NOTIFICATION_ID, notification)
    }

    private fun postNewActivity(workout: app.pulse.core.model.Workout) {
        val manager = getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(
            NotificationChannel(NEW_ACTIVITY_CHANNEL_ID, getString(R.string.new_activity_channel), NotificationManager.IMPORTANCE_DEFAULT),
        )
        val minutes = workout.durationSeconds / SECONDS_PER_MINUTE
        val detail = listOfNotNull(
            workout.distanceMeters?.takeIf { it > 0 }?.let { String.format(java.util.Locale.US, "%.2f km", it / METERS_PER_KM) },
            getString(R.string.new_activity_minutes, minutes),
        ).joinToString(" · ")
        val open = android.app.PendingIntent.getActivity(
            this,
            workout.id.hashCode(),
            Intent(packageManager.getLaunchIntentForPackage(packageName))
                .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP)
                .putExtra(app.pulse.EXTRA_OPEN_WORKOUT, workout.id),
            android.app.PendingIntent.FLAG_UPDATE_CURRENT or android.app.PendingIntent.FLAG_IMMUTABLE,
        )
        val notification = NotificationCompat.Builder(this, NEW_ACTIVITY_CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_gpulse)
            .setContentTitle(workout.title.ifBlank { getString(R.string.new_activity_title) })
            .setContentText(detail)
            .setContentIntent(open)
            .setAutoCancel(true)
            .build()
        manager.notify(workout.id.hashCode(), notification)
    }

    /** Opens the app; what tapping the connection alerts and the ongoing notification does. */
    private fun openAppIntent(): android.app.PendingIntent = android.app.PendingIntent.getActivity(
        this,
        0,
        packageManager.getLaunchIntentForPackage(packageName),
        android.app.PendingIntent.FLAG_UPDATE_CURRENT or android.app.PendingIntent.FLAG_IMMUTABLE,
    )

    private fun postConnectionAlert(@androidx.annotation.StringRes text: Int) {
        val manager = getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(
            NotificationChannel(ALERT_CHANNEL_ID, getString(R.string.watch_alert_channel), NotificationManager.IMPORTANCE_DEFAULT),
        )
        val notification = NotificationCompat.Builder(this, ALERT_CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_gpulse)
            .setContentTitle(getString(text))
            .setContentIntent(openAppIntent())
            .setAutoCancel(true)
            .build()
        manager.notify(ALERT_NOTIFICATION_ID, notification)
    }

    private val bluetoothWatcher = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            val state = if (intent.action == BluetoothAdapter.ACTION_STATE_CHANGED) {
                intent.getIntExtra(BluetoothAdapter.EXTRA_STATE, BluetoothAdapter.ERROR)
            } else {
                BluetoothAdapter.ERROR
            }
            val notifications = EntryPointAccessors.fromApplication(applicationContext, SyncEntryPoint::class.java).notifications()
            Log.d(TAG, "Bluetooth event ${intent.action} state=$state reason=${intent.getIntExtra("android.bluetooth.device.extra.REASON", -1)}")
            when {
                state == BluetoothAdapter.STATE_TURNING_OFF || state == BluetoothAdapter.STATE_OFF -> notifications.bluetoothOff()
                // The watch reaching the phone by itself is as good a moment to connect as Bluetooth coming back.
                // Like the original, a lost pairing key ends the link; the loop then waits until the watch is paired again.
                intent.action == ACTION_KEY_MISSING -> notifications.bluetoothOff()
                state == BluetoothAdapter.STATE_ON || intent.action == BluetoothDevice.ACTION_ACL_CONNECTED ||
                    intent.action == BluetoothDevice.ACTION_BOND_STATE_CHANGED -> notifications.nudge()
            }
        }
    }

    override fun onCreate() {
        super.onCreate()
        ContextCompat.registerReceiver(
            this,
            bluetoothWatcher,
            IntentFilter(BluetoothAdapter.ACTION_STATE_CHANGED).apply {
                addAction(BluetoothDevice.ACTION_ACL_CONNECTED)
                addAction(BluetoothDevice.ACTION_ACL_DISCONNECTED)
                addAction(BluetoothDevice.ACTION_BOND_STATE_CHANGED)
                addAction(ACTION_KEY_MISSING)
            },
            ContextCompat.RECEIVER_EXPORTED,
        )
    }

    override fun onDestroy() {
        findPhone.stop()
        NotificationActionBridge.findPhone = null
        NotificationActionBridge.stopFindingPhone = null
        phoneMedia.stop()
        NotificationActionBridge.distanceCalibration = null
        NotificationActionBridge.distanceCalibrationCancelled = null
        NotificationActionBridge.deviceBattery = null
        NotificationActionBridge.smsSender = null
        NotificationActionBridge.calendarReader = null
        runCatching { unregisterReceiver(bluetoothWatcher) }
        scope.cancel()
        super.onDestroy()
    }

    private fun startInForeground() {
        val manager = getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(
            NotificationChannel(CHANNEL_ID, getString(R.string.live_channel), NotificationManager.IMPORTANCE_MIN),
        )
        val notification: Notification = NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_gpulse)
            .setContentTitle(getString(R.string.live_title))
            .setContentText(getString(R.string.live_text))
            .setContentIntent(openAppIntent())
            .setOngoing(true)
            .setPriority(NotificationCompat.PRIORITY_MIN)
            .build()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(NOTIFICATION_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE)
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
    }

    private companion object {
        const val TAG = "PulseWatch"
        const val ACTION_KEY_MISSING = "android.bluetooth.device.action.KEY_MISSING"
        const val MILLIS_PER_SECOND = 1_000L
        const val SECONDS_PER_MINUTE = 60
        const val METERS_PER_KM = 1_000.0
        const val NEW_ACTIVITIES_PREFS = "new_activities"
        const val SEEN_KEY = "seen_start"
        const val NOTHING_SEEN = -1L
        const val WATCH_WORKOUT_PREFIX = "a-"
        const val NEW_ACTIVITY_CHANNEL_ID = "new_activities"
        const val BATTERY_CHANNEL_ID = "watch_battery"
        const val BATTERY_NOTIFICATION_ID = 43
        const val BATTERY_NORMAL = 1
        const val BATTERY_LOW = 2
        const val BATTERY_CRITICAL = 3
        const val BATTERY_FULLY_CHARGED = 5
        const val BATTERY_LOW_PULSE_OX = 7
        const val MAX_CALENDAR_ROWS = 500
        const val CHANNEL_ID = "live_link"
        const val NOTIFICATION_ID = 7
        const val ALERT_CHANNEL_ID = "watch_connection"
        const val ALERT_NOTIFICATION_ID = 8
    }
}

/** Starts or stops the always-on link; harmless if the system refuses a start from the background. */
internal fun applyLiveLink(context: Context, enabled: Boolean) {
    val intent = Intent(context, LiveLinkService::class.java)
    if (!enabled) {
        context.stopService(intent)
        return
    }
    if (!context.canSyncWatch()) return
    runCatching { ContextCompat.startForegroundService(context, intent) }
}
