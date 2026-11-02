package app.pulse.navigation

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import app.pulse.core.model.HealthTopic
import app.pulse.feature.calendar.CalendarRoute
import app.pulse.feature.home.HomeEditRoute
import app.pulse.feature.home.HomeRoute
import app.pulse.feature.metrics.HealthDetailRoute
import app.pulse.feature.metrics.HealthRoute
import app.pulse.feature.settings.SettingsRoute
import app.pulse.feature.setup.FeaturesRoute
import app.pulse.feature.setup.GarminConnectionRoute
import app.pulse.feature.training.TrainingRoute
import app.pulse.feature.training.WorkoutDetailRoute

@Composable
internal fun PulseNavGraph(
    navController: NavHostController,
    onDisconnected: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val back: () -> Unit = { navController.popBackStack() }
    val openWorkout: (Long) -> Unit = { id -> navController.navigate(WorkoutDetailDestination(id)) }
    val openTopic: (HealthTopic) -> Unit = { topic -> navController.navigate(HealthDetailDestination(topic.name)) }
    NavHost(navController = navController, startDestination = HomeDestination, modifier = modifier) {
        composable<HomeDestination> {
            HomeRoute(
                onOpenTopic = openTopic,
                onOpenWorkout = openWorkout,
                onOpenConnection = { navController.navigate(ConnectionDestination) },
                onEdit = { navController.navigate(HomeEditDestination) },
            )
        }
        composable<HomeEditDestination> { HomeEditRoute(onBack = back) }
        composable<CalendarDestination> { CalendarRoute(onOpenWorkout = openWorkout) }
        composable<HealthDestination> { HealthRoute(onOpenTopic = openTopic) }
        composable<HealthDetailDestination> { HealthDetailRoute(onBack = back) }
        composable<TrainingDestination> { TrainingRoute(onOpenWorkout = openWorkout) }
        composable<WorkoutDetailDestination> { WorkoutDetailRoute(onBack = back) }
        composable<SettingsDestination> {
            SettingsRoute(
                onOpenConnection = { navController.navigate(ConnectionDestination) },
                onOpenFeatures = { navController.navigate(FeaturesDestination) },
            )
        }
        composable<ConnectionDestination> { GarminConnectionRoute(onBack = back, onDisconnected = onDisconnected) }
        composable<FeaturesDestination> { FeaturesRoute(onBack = back) }
    }
}
