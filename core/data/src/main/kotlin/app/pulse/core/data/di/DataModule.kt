package app.pulse.core.data.di

import app.pulse.core.data.repository.ComputedPerformanceRepository
import app.pulse.core.data.repository.FitDailyMetricsRepository
import app.pulse.core.data.repository.FitDayHistoryRepository
import app.pulse.core.data.repository.FitRecordsRepository
import app.pulse.core.data.repository.FitTrendsRepository
import app.pulse.core.data.repository.WorkoutRepositoryImpl
import app.pulse.core.data.repository.BackupRepository
import app.pulse.core.data.repository.BleWatchMenuRepository
import app.pulse.core.data.repository.BleWatchNotificationRepository
import app.pulse.core.data.repository.WatchNotificationRepository
import app.pulse.core.data.repository.WatchMenuRepository
import app.pulse.core.data.repository.BodyLogRepository
import app.pulse.core.data.repository.BodyLogRepositoryImpl
import app.pulse.core.data.repository.BlePairingRepository
import app.pulse.core.data.repository.BleWatchRepository
import app.pulse.core.data.repository.DailyMetricsRepository
import app.pulse.core.data.repository.DataStoreUserPreferencesRepository
import app.pulse.core.data.repository.DayHistoryRepository
import app.pulse.core.data.repository.ManualWorkoutRepository
import app.pulse.core.data.repository.ManualWorkoutRepositoryImpl
import app.pulse.core.data.repository.OutboxWatchFilesRepository
import app.pulse.core.data.repository.PairingRepository
import app.pulse.core.data.repository.PerformanceRepository
import app.pulse.core.data.repository.RecordsRepository
import app.pulse.core.data.repository.TrendsRepository
import app.pulse.core.data.repository.UserPreferencesRepository
import app.pulse.core.data.repository.WatchFilesRepository
import app.pulse.core.data.repository.WatchRepository
import app.pulse.core.data.repository.WorkoutRepository
import app.pulse.core.data.repository.ZipBackupRepository
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
internal abstract class DataModule {
    @Binds @Singleton
    abstract fun bindDailyMetrics(impl: FitDailyMetricsRepository): DailyMetricsRepository

    @Binds @Singleton
    abstract fun bindWorkouts(impl: WorkoutRepositoryImpl): WorkoutRepository

    @Binds @Singleton
    abstract fun bindManualWorkouts(impl: ManualWorkoutRepositoryImpl): ManualWorkoutRepository

    @Binds @Singleton
    abstract fun bindWatchNotifications(impl: BleWatchNotificationRepository): WatchNotificationRepository

    @Binds @Singleton
    abstract fun bindWatchMenu(impl: BleWatchMenuRepository): WatchMenuRepository

    @Binds @Singleton
    abstract fun bindBodyLog(impl: BodyLogRepositoryImpl): BodyLogRepository

    @Binds @Singleton
    abstract fun bindHistory(impl: FitDayHistoryRepository): DayHistoryRepository

    @Binds @Singleton
    abstract fun bindWatch(impl: BleWatchRepository): WatchRepository

    @Binds @Singleton
    abstract fun bindPerformance(impl: ComputedPerformanceRepository): PerformanceRepository

    @Binds @Singleton
    abstract fun bindRecords(impl: FitRecordsRepository): RecordsRepository

    @Binds @Singleton
    abstract fun bindTrends(impl: FitTrendsRepository): TrendsRepository

    @Binds @Singleton
    abstract fun bindWatchFiles(impl: OutboxWatchFilesRepository): WatchFilesRepository

    @Binds @Singleton
    abstract fun bindPairing(impl: BlePairingRepository): PairingRepository

    @Binds @Singleton
    abstract fun bindBackup(impl: ZipBackupRepository): BackupRepository

    @Binds @Singleton
    abstract fun bindPreferences(impl: DataStoreUserPreferencesRepository): UserPreferencesRepository
}
