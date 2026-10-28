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
