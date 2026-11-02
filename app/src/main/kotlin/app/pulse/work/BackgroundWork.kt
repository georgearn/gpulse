package app.pulse.work

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import app.pulse.EXTRA_OPEN_CONNECTION
import app.pulse.MainActivity
import app.pulse.R
import app.pulse.core.data.repository.GarminRepository
import app.pulse.core.data.repository.RefreshProblem
import app.pulse.core.data.repository.UserPreferencesRepository
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.flow.first
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import java.util.concurrent.TimeUnit

private const val REFRESH_WORK = "background_refresh"
private const val EXPIRY_WORK = "key_expiry_check"
private const val REFRESH_HOURS = 6L
private const val CHANNEL_ID = "key_reminders"
private const val NOTIFICATION_ID = 1001

/** The days before the key runs out at which a reminder is sent; the last one, 0, is the day it expires. */
internal val REMINDER_DAYS = listOf(14, 3, 0)

@EntryPoint
@InstallIn(SingletonComponent::class)
internal interface WorkEntryPoint {
    fun repository(): GarminRepository
    fun preferences(): UserPreferencesRepository
}

internal fun scheduleBackgroundWork(context: Context) {
    val manager = WorkManager.getInstance(context)
    val network = Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()
    manager.enqueueUniquePeriodicWork(
        REFRESH_WORK,
        ExistingPeriodicWorkPolicy.KEEP,
        PeriodicWorkRequestBuilder<RefreshWorker>(REFRESH_HOURS, TimeUnit.HOURS).setConstraints(network).build(),
    )
    manager.enqueueUniquePeriodicWork(
        EXPIRY_WORK,
        ExistingPeriodicWorkPolicy.KEEP,
        PeriodicWorkRequestBuilder<KeyExpiryWorker>(1, TimeUnit.DAYS).build(),
    )
}

/** Fetches what changed, so the app opens with current data. Does nothing before setup is done. */
internal class RefreshWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val entry = EntryPointAccessors.fromApplication(applicationContext, WorkEntryPoint::class.java)
        if (entry.preferences().preferences.first().setupDone) entry.repository().refresh()
        return Result.success()
    }
}

/**
 * Reminds the user before the Personal API key runs out: 14 days, 3 days and on the day. A key Garmin has refused gets
 * its own reminder. Each reminder is sent once.
 */
internal class KeyExpiryWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val entry = EntryPointAccessors.fromApplication(applicationContext, WorkEntryPoint::class.java)
        val prefs = entry.preferences().preferences.first()
        if (!prefs.setupDone) return Result.success()
        val memory = applicationContext.getSharedPreferences("key_reminders", Context.MODE_PRIVATE)
        val expiresOn = prefs.keyExpiresOn
        val daysLeft = expiresOn?.let { ChronoUnit.DAYS.between(LocalDate.now(), it).toInt() }
        val rejected = entry.repository().status.value.problem == RefreshProblem.KeyRejected

        // The reminder level is how many of the stages the key has passed; a replaced key resets it through its new date.
        val level = daysLeft?.let { left -> REMINDER_DAYS.count { left <= it } } ?: 0
        val stateKey = "level_${expiresOn ?: "none"}"
        val last = memory.getInt(stateKey, 0)
        when {
            rejected && !memory.getBoolean("rejected_sent", false) -> {
                notify(R.string.key_rejected_title, applicationContext.getString(R.string.key_rejected_text))
                memory.edit().putBoolean("rejected_sent", true).apply()
            }
            !rejected && memory.getBoolean("rejected_sent", false) -> memory.edit().putBoolean("rejected_sent", false).apply()
        }
        if (daysLeft != null && level > last) {
            if (daysLeft <= 0) {
                notify(R.string.key_expired_title, applicationContext.getString(R.string.key_expired_text))
            } else {
                notify(R.string.key_expiring_title, applicationContext.getString(R.string.key_expiring_text, daysLeft))
            }
            memory.edit().putInt(stateKey, level).apply()
        }
        return Result.success()
    }

    private fun notify(titleRes: Int, text: String) {
        if (ContextCompat.checkSelfPermission(applicationContext, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) return
        val manager = applicationContext.getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(
            NotificationChannel(CHANNEL_ID, applicationContext.getString(R.string.key_channel), NotificationManager.IMPORTANCE_DEFAULT),
        )
        val open = PendingIntent.getActivity(
            applicationContext,
            0,
            Intent(applicationContext, MainActivity::class.java).putExtra(EXTRA_OPEN_CONNECTION, true).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val notification = NotificationCompat.Builder(applicationContext, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_gpulse)
            .setContentTitle(applicationContext.getString(titleRes))
            .setContentText(text)
            .setContentIntent(open)
            .setAutoCancel(true)
            .build()
        manager.notify(NOTIFICATION_ID, notification)
    }
}
