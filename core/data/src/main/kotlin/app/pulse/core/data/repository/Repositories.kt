package app.pulse.core.data.repository

import app.pulse.core.model.DailySummary
import app.pulse.core.model.DayRecord
import app.pulse.core.model.HomeMetric
import app.pulse.core.model.WorkoutDetail
import java.time.YearMonth
import app.pulse.core.model.HeroMode
import app.pulse.core.model.ColorPalette
import app.pulse.core.model.ThemeMode
import app.pulse.core.model.UnitSystem
import app.pulse.core.model.UserPreferences
import app.pulse.core.model.WatchStatus
import app.pulse.core.model.WatchSyncStatus
import app.pulse.core.model.WeekSummary
import app.pulse.core.model.Workout
import kotlinx.coroutines.flow.Flow

interface DailyMetricsRepository {
    fun observeToday(): Flow<DailySummary>
}

interface WorkoutRepository {
    fun observeWorkouts(): Flow<List<Workout>>
    fun observeWeekSummary(): Flow<WeekSummary>
    fun observeWorkoutDetail(id: String): Flow<WorkoutDetail?>

    /** The workout's GPS track as a GPX file: its suggested file name and the text. Null when it has no track. */
    suspend fun exportGpx(id: String): Pair<String, String>?

    /** Saves the user's changes to a workout, as the original's Edit Activity does (name, type, time, distance, calories, note). */
    suspend fun editWorkout(id: String, edit: app.pulse.core.model.WorkoutEdit)

    /** Puts a workout back to what the watch recorded. */
    suspend fun resetWorkout(id: String)

    /** Removes a workout from the lists; the watch's file stays on the phone. */
    suspend fun deleteWorkout(id: String)
}

interface DayHistoryRepository {
    fun observeMonth(month: YearMonth): Flow<List<DayRecord>>
    fun observeWorkouts(ids: List<String>): Flow<List<Workout>>
}

interface WatchRepository {
    fun observeStatus(): Flow<WatchStatus?>
    fun observeSync(): Flow<WatchSyncStatus>
    suspend fun sync()
}

interface UserPreferencesRepository {
    val preferences: Flow<UserPreferences>
    suspend fun setThemeMode(mode: ThemeMode)
    suspend fun setPalette(palette: ColorPalette)
    suspend fun setLanguageTag(tag: String)
    suspend fun setUnitSystem(system: UnitSystem)
    suspend fun setHeroMode(mode: HeroMode)
    suspend fun setHomeMetrics(metrics: List<HomeMetric>)
    suspend fun setAutoSync(enabled: Boolean)
    suspend fun setArchiveSyncedFiles(enabled: Boolean)
    suspend fun setForwardNotifications(enabled: Boolean)

    suspend fun setWatchConnectionAlerts(enabled: Boolean)

    /** Empty to follow the watch's own position. */
    suspend fun setWeatherCity(city: String)
    suspend fun setNotificationAppBlocked(packageName: String, blocked: Boolean)

    suspend fun setNotificationAppsBlocked(packageNames: Set<String>, blocked: Boolean)
}
