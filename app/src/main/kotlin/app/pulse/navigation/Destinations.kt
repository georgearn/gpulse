package app.pulse.navigation

import androidx.annotation.StringRes
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.FitnessCenter
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.ui.graphics.vector.ImageVector
import app.pulse.R
import kotlinx.serialization.Serializable
import kotlin.reflect.KClass

@Serializable
internal data object HomeDestination

@Serializable
internal data object CalendarDestination

@Serializable
internal data class TrainingDestination(val tab: Int = 0)

@Serializable
internal data object SettingsDestination

@Serializable
internal data object HomeEditDestination

@Serializable
internal data object LogWorkoutDestination

@Serializable
internal data object PairingDestination

@Serializable
internal data object WatchFilesDestination

@Serializable
internal data object WatchMenuDestination

@Serializable
internal data object NotificationAppsDestination

@Serializable
internal data class MetricsDestination(val metric: String)

@Serializable
internal data class WorkoutDetailDestination(val workoutId: String)

internal enum class TopLevelDestination(
    val route: Any,
    val routeClass: KClass<*>,
    @StringRes val labelRes: Int,
    val icon: ImageVector,
) {
    Home(HomeDestination, HomeDestination::class, R.string.nav_home, Icons.Outlined.Home),
    Calendar(CalendarDestination, CalendarDestination::class, R.string.nav_calendar, Icons.Outlined.CalendarMonth),
    Training(TrainingDestination(), TrainingDestination::class, R.string.nav_training, Icons.Outlined.FitnessCenter),
    Settings(SettingsDestination, SettingsDestination::class, R.string.nav_settings, Icons.Outlined.Settings),
}
