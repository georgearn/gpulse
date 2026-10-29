package app.pulse.sync

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.content.ContextCompat
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import app.pulse.core.data.repository.UserPreferencesRepository
import app.pulse.core.data.repository.WatchNotificationRepository
import app.pulse.core.data.repository.WatchRepository
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.flow.first
import java.util.concurrent.TimeUnit

/** Same cadence as the original app: every 3 minutes while it is open, every 15 minutes in the background. */
internal const val FOREGROUND_SYNC_MINUTES = 3L
private const val BACKGROUND_SYNC_MINUTES = 15L
private const val BACKGROUND_FLEX_MINUTES = 5L
private const val WORK_NAME = "background_auto_sync"

@EntryPoint
@InstallIn(SingletonComponent::class)
internal interface SyncEntryPoint {
    fun watchRepository(): WatchRepository
    fun preferences(): UserPreferencesRepository
    fun notifications(): WatchNotificationRepository
    fun workouts(): app.pulse.core.data.repository.WorkoutRepository
}

/** Bluetooth permission is a runtime grant on Android 12+; without it a sync attempt would only fail loudly. */
internal fun Context.canSyncWatch(): Boolean =
    Build.VERSION.SDK_INT < Build.VERSION_CODES.S ||
        ContextCompat.checkSelfPermission(this, Manifest.permission.BLUETOOTH_CONNECT) == PackageManager.PERMISSION_GRANTED

internal class AutoSyncWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val entry = EntryPointAccessors.fromApplication(applicationContext, SyncEntryPoint::class.java)
        if (entry.preferences().preferences.first().autoSync && applicationContext.canSyncWatch()) {
            entry.watchRepository().sync()
        }
        return Result.success()
    }
}

internal fun scheduleBackgroundSync(context: Context, enabled: Boolean) {
    val manager = WorkManager.getInstance(context)
    if (!enabled) {
        manager.cancelUniqueWork(WORK_NAME)
        return
    }
    val request = PeriodicWorkRequestBuilder<AutoSyncWorker>(
        BACKGROUND_SYNC_MINUTES, TimeUnit.MINUTES,
        BACKGROUND_FLEX_MINUTES, TimeUnit.MINUTES,
    ).setConstraints(Constraints.NONE).build()
    manager.enqueueUniquePeriodicWork(WORK_NAME, ExistingPeriodicWorkPolicy.UPDATE, request)
}
