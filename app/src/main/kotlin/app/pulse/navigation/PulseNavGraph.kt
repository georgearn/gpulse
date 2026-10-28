package app.pulse.navigation

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.toRoute
import app.pulse.feature.calendar.CalendarRoute
import app.pulse.feature.device.PairingRoute
import app.pulse.feature.device.WatchFilesRoute
import app.pulse.feature.device.WatchMenuRoute
import app.pulse.feature.home.HomeEditRoute
import app.pulse.feature.home.HomeRoute
import app.pulse.feature.metrics.MetricsRoute
import app.pulse.feature.settings.NotificationAppsRoute
import app.pulse.feature.settings.SettingsRoute
import app.pulse.feature.training.LogWorkoutRoute
import app.pulse.feature.training.TrainingRoute
import app.pulse.feature.training.WorkoutDetailRoute
import app.pulse.openMetric

@Composable
internal fun PulseNavGraph(
    navController: NavHostController,
    startDestination: Any,
    modifier: Modifier = Modifier,
) {
    val back: () -> Unit = { navController.popBackStack() }
    val openWorkout: (String) -> Unit = { id -> navController.navigate(WorkoutDetailDestination(id)) }
    NavHost(navController = navController, startDestination = startDestination, modifier = modifier) {
        composable<HomeDestination> {
            HomeRoute(
                onOpenWatch = { navController.navigate(SettingsDestination) },
                onEdit = { navController.navigate(HomeEditDestination) },
                onOpenMetric = { metric -> openMetric({ navController.navigate(it) }, metric) },
                onOpenWorkout = openWorkout,
            )
        }
        composable<HomeEditDestination> { HomeEditRoute(onBack = back) }
        composable<MetricsDestination> { MetricsRoute(onBack = back) }
        composable<CalendarDestination> { CalendarRoute(onOpenWorkout = openWorkout) }
        composable<TrainingDestination> { entry ->
            TrainingRoute(
                onOpenWorkout = openWorkout,
                onLogWorkout = { navController.navigate(LogWorkoutDestination) },
                initialTab = entry.toRoute<TrainingDestination>().tab,
            )
        }
        composable<LogWorkoutDestination> { LogWorkoutRoute(onClose = back) }
        composable<WorkoutDetailDestination> { WorkoutDetailRoute(onBack = back) }
        composable<SettingsDestination> {
            SettingsRoute(
                onPairWatch = { navController.navigate(PairingDestination) },
                onOpenWatchFiles = { navController.navigate(WatchFilesDestination) },
                onOpenWatchMenu = { navController.navigate(WatchMenuDestination) },
                onOpenNotificationApps = { navController.navigate(NotificationAppsDestination) },
            )
        }
        composable<NotificationAppsDestination> { NotificationAppsRoute(onBack = back) }
        composable<WatchMenuDestination> { WatchMenuRoute(onBack = back) }
        composable<PairingDestination> { PairingRoute(onClose = back) }
        composable<WatchFilesDestination> { WatchFilesRoute(onBack = back) }
    }
}
