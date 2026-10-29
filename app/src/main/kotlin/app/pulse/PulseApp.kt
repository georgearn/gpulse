package app.pulse

import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import app.pulse.core.model.HomeMetric
import app.pulse.navigation.HomeDestination
import app.pulse.navigation.MetricsDestination
import app.pulse.navigation.PulseNavGraph
import app.pulse.navigation.SettingsDestination
import app.pulse.navigation.TopLevelDestination
import app.pulse.navigation.TrainingDestination
import app.pulse.navigation.WorkoutDetailDestination
import app.pulse.navigation.toTrendMetric

@Composable
internal fun PulseApp(launchTarget: String? = null, onLaunched: () -> Unit = {}) {
    val navController = rememberNavController()
    // A tapped notification lands on its target with the home screen underneath, as the original's notifications do
    // (they build the dashboard and then the target on the back stack): "workout:<id>" or "watch".
    LaunchedEffect(launchTarget) {
        when {
            launchTarget == null -> Unit
            launchTarget.startsWith(WORKOUT_TARGET) -> navController.navigate(WorkoutDetailDestination(launchTarget.removePrefix(WORKOUT_TARGET)))
            launchTarget == WATCH_TARGET -> navController.navigate(SettingsDestination)
        }
        if (launchTarget != null) onLaunched()
    }
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentDestination = backStackEntry?.destination
    val showBottomBar = TopLevelDestination.entries.any { top ->
        currentDestination?.hierarchy?.any { it.hasRoute(top.routeClass) } == true
    }

    Scaffold(
        bottomBar = {
            if (showBottomBar) {
                NavigationBar(containerColor = MaterialTheme.colorScheme.surfaceContainerLowest) {
                    TopLevelDestination.entries.forEach { destination ->
                        NavigationBarItem(
                            selected = currentDestination?.hierarchy?.any { it.hasRoute(destination.routeClass) } == true,
                            onClick = {
                                navController.navigate(destination.route) {
                                    popUpTo(navController.graph.findStartDestination().id) { saveState = true }
                                    launchSingleTop = true
                                    restoreState = true
                                }
                            },
                            icon = { Icon(destination.icon, contentDescription = null) },
                            label = { Text(stringResource(destination.labelRes)) },
                            colors = NavigationBarItemDefaults.colors(
                                indicatorColor = MaterialTheme.colorScheme.secondary,
                                selectedIconColor = MaterialTheme.colorScheme.onSecondary,
                                selectedTextColor = MaterialTheme.colorScheme.onSurface,
                            ),
                        )
                    }
                }
            }
        },
    ) { innerPadding ->
        PulseNavGraph(
            navController = navController,
            startDestination = HomeDestination,
            modifier = Modifier.padding(innerPadding),
        )
    }
}

internal fun openMetric(navigate: (Any) -> Unit, metric: HomeMetric) {
    val trend = metric.toTrendMetric()
    when {
        trend != null -> navigate(MetricsDestination(trend.name))
        metric == HomeMetric.FitnessAge -> navigate(TrainingDestination(tab = PERFORMANCE_TAB))
    }
}

private const val PERFORMANCE_TAB = 1
private const val WORKOUT_TARGET = "workout:"
private const val WATCH_TARGET = "watch"
