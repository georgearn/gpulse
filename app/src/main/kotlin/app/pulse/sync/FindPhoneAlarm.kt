package app.pulse.sync

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.Ringtone
import android.media.RingtoneManager
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import androidx.core.app.NotificationCompat
import app.pulse.R
import app.pulse.core.model.NotificationActionBridge
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * The phone's side of "find my phone", as the original app does it: when the watch asks, the phone makes itself noticed
 * with a sound on its speaker, a repeating vibration, a blinking flashlight and a notification that stops it all. It
 * ends after the time the watch gave, or when the watch cancels, or when the notification is tapped.
 */
internal class FindPhoneAlarm(private val context: Context, private val scope: CoroutineScope) {
    private var job: Job? = null
    private var ringtone: Ringtone? = null
    private var savedVolume: Int? = null

    fun start(seconds: Int) {
        stop()
        val length = if (seconds > 0) seconds else DEFAULT_SECONDS
        showNotification()
        startSound()
        startVibration()
        job = scope.launch {
            val camera = context.getSystemService(CameraManager::class.java)
            val torch = camera?.cameraIdList?.firstOrNull {
                camera.getCameraCharacteristics(it).get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
            }
            val endsAt = System.currentTimeMillis() + length * MILLIS
            var on = false
            try {
                while (System.currentTimeMillis() < endsAt) {
                    on = !on
                    if (torch != null) runCatching { camera.setTorchMode(torch, on) }
                    delay(BLINK_MS)
                }
            } finally {
                if (torch != null) runCatching { camera.setTorchMode(torch, false) }
            }
            stop()
        }
    }

    fun stop() {
        job?.cancel()
        job = null
        ringtone?.stop()
        ringtone = null
        savedVolume?.let { context.getSystemService(AudioManager::class.java)?.setStreamVolume(AudioManager.STREAM_ALARM, it, 0) }
        savedVolume = null
        context.getSystemService(Vibrator::class.java)?.cancel()
        context.getSystemService(NotificationManager::class.java)?.cancel(NOTIFICATION_ID)
    }

    private fun startSound() {
        val audio = context.getSystemService(AudioManager::class.java) ?: return
        savedVolume = audio.getStreamVolume(AudioManager.STREAM_ALARM)
        audio.setStreamVolume(AudioManager.STREAM_ALARM, audio.getStreamMaxVolume(AudioManager.STREAM_ALARM), 0)
        val tone = RingtoneManager.getRingtone(context, RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)) ?: return
        tone.audioAttributes = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_ALARM)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
            .build()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) tone.isLooping = true
        tone.play()
        ringtone = tone
    }

    private fun startVibration() {
        // The original's pattern: no wait, one second on, 0.6 seconds off, repeating from the start.
        context.getSystemService(Vibrator::class.java)?.vibrate(VibrationEffect.createWaveform(longArrayOf(0, VIBRATE_ON_MS, VIBRATE_OFF_MS), 0))
    }

    private fun showNotification() {
        val manager = context.getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(
            NotificationChannel(CHANNEL_ID, context.getString(R.string.find_phone_channel), NotificationManager.IMPORTANCE_HIGH),
        )
        val stop = PendingIntent.getBroadcast(
            context,
            0,
            Intent(context, FindPhoneStopReceiver::class.java).setAction(ACTION_STOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        manager.notify(
            NOTIFICATION_ID,
            NotificationCompat.Builder(context, CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_stat_gpulse)
                .setContentTitle(context.getString(R.string.find_phone_title))
                .setContentText(context.getString(R.string.find_phone_text))
                .setCategory(NotificationCompat.CATEGORY_ALARM)
                .setPriority(NotificationCompat.PRIORITY_MAX)
                .setOngoing(true)
                .setContentIntent(stop)
                .addAction(0, context.getString(R.string.find_phone_stop), stop)
                .build(),
        )
    }

    private companion object {
        const val CHANNEL_ID = "find_phone"
        const val NOTIFICATION_ID = 9
        const val ACTION_STOP = "app.pulse.action.STOP_FIND_PHONE"
        const val DEFAULT_SECONDS = 30
        const val MILLIS = 1_000L
        const val BLINK_MS = 400L
        const val VIBRATE_ON_MS = 1_000L
        const val VIBRATE_OFF_MS = 600L
    }
}

/** The "Stop" button of the find-my-phone notification. */
internal class FindPhoneStopReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        NotificationActionBridge.stopFindingPhone?.invoke()
    }
}
