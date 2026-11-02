package app.pulse.navigation

import androidx.annotation.StringRes
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.FitnessCenter
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.MonitorHeart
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
internal data object HomeEditDestination

@Serializable
internal data object HealthDestination

@Serializable
internal data object TrainingDestination

@Serializable
internal data object SettingsDestination

@Serializable
internal data class HealthDetailDestination(val topic: String)

@Serializable
internal data class WorkoutDetailDestination(val workoutId: Long)

@Serializable
internal data object ConnectionDestination

@Serializable
internal data object FeaturesDestination

internal enum class TopLevelDestination(
    val route: Any,
    val routeClass: KClass<*>,
    @StringRes val labelRes: Int,
    val icon: ImageVector,
) {
    Home(HomeDestination, HomeDestination::class, R.string.nav_home, Icons.Outlined.Home),
    Calendar(CalendarDestination, CalendarDestination::class, R.string.nav_calendar, Icons.Outlined.CalendarMonth),
    Health(HealthDestination, HealthDestination::class, R.string.nav_health, Icons.Outlined.MonitorHeart),
    Training(TrainingDestination, TrainingDestination::class, R.string.nav_training, Icons.Outlined.FitnessCenter),
    Settings(SettingsDestination, SettingsDestination::class, R.string.nav_settings, Icons.Outlined.Settings),
}
