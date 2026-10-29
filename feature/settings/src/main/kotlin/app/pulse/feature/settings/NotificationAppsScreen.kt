package app.pulse.feature.settings

import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle

/** Lists the installed apps with a switch each: on means their notifications are shown on the watch. */
@Composable
fun NotificationAppsRoute(onBack: () -> Unit, modifier: Modifier = Modifier) {
    val viewModel: NotificationAppsViewModel = hiltViewModel()
    val apps by viewModel.apps.collectAsStateWithLifecycle()
    Column(modifier = modifier.fillMaxSize().padding(horizontal = 12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.notification_apps_back))
            }
            Column {
                Text(stringResource(R.string.notification_apps_title), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.ExtraBold)
                Text(
                    stringResource(R.string.notification_apps_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        val list = apps
        if (list != null) {
            val anyAllowed = list.any { it.allowed }
            TextButton(onClick = { viewModel.setAllAllowed(!anyAllowed) }, modifier = Modifier.padding(horizontal = 4.dp)) {
                Text(stringResource(if (anyAllowed) R.string.notification_apps_deselect_all else R.string.notification_apps_select_all))
            }
        }
        if (list == null) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
        } else {
            LazyColumn(modifier = Modifier.fillMaxSize()) {
                items(list, key = { it.packageName }) { app ->
                    ListItem(
                        modifier = Modifier.clickable { viewModel.setAllowed(app, !app.allowed) },
                        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                        leadingContent = { Image(app.icon, contentDescription = null, modifier = Modifier.size(40.dp)) },
                        headlineContent = { Text(app.label) },
                        trailingContent = { Switch(checked = app.allowed, onCheckedChange = { viewModel.setAllowed(app, it) }) },
                    )
                }
            }
        }
    }
}
