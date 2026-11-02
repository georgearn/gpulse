package app.pulse

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import app.pulse.core.designsystem.component.FloatingNavBar
import app.pulse.core.designsystem.component.FloatingNavItem
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import app.pulse.feature.setup.SetupRoute
import app.pulse.navigation.ConnectionDestination
import app.pulse.navigation.PulseNavGraph
import app.pulse.navigation.TopLevelDestination

/** The app once setup is done; before that, the setup flow fills the screen. */
@Composable
internal fun PulseApp(setupDone: Boolean, openConnection: Boolean, onConnectionOpened: () -> Unit) {
    if (!setupDone) {
        val askForNotifications = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {}
        SetupRoute(
            onFinished = {
                // Reminders about the key running out are notifications.
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) askForNotifications.launch(Manifest.permission.POST_NOTIFICATIONS)
            },
        )
        return
    }
    val navController = rememberNavController()
    LaunchedEffect(openConnection) {
        if (openConnection) {
            navController.navigate(ConnectionDestination)
            onConnectionOpened()
        }
    }
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentDestination = backStackEntry?.destination
    val showBottomBar = TopLevelDestination.entries.any { top -> currentDestination?.hierarchy?.any { it.hasRoute(top.routeClass) } == true }

    Scaffold(
        bottomBar = {
            if (showBottomBar) {
                FloatingNavBar(
                    TopLevelDestination.entries.map { destination ->
                        FloatingNavItem(
                            label = stringResource(destination.labelRes),
                            icon = destination.icon,
                            selected = currentDestination?.hierarchy?.any { it.hasRoute(destination.routeClass) } == true,
                            onClick = {
                                navController.navigate(destination.route) {
                                    popUpTo(navController.graph.findStartDestination().id) { saveState = true }
                                    launchSingleTop = true
                                    restoreState = true
                                }
                            },
                        )
                    },
                )
            }
        },
    ) { innerPadding ->
        PulseNavGraph(
            navController = navController,
            onDisconnected = {},
            modifier = Modifier.padding(innerPadding),
        )
    }
}
