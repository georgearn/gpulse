package app.pulse.feature.settings

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Sms
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Watch
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import app.pulse.core.designsystem.component.SettingsGroup
import app.pulse.core.designsystem.component.SettingsRow
import app.pulse.core.designsystem.component.SettingsSwitchRow

/** Sending the phone's notifications to the watch: the switch, which apps may send, and Android's access grant. */
@Composable
internal fun NotificationsGroup(state: SettingsUiState, actions: SettingsActions, onOpenNotificationApps: () -> Unit) {
    val context = LocalContext.current
    val photoPermission = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) Manifest.permission.READ_MEDIA_IMAGES else Manifest.permission.READ_EXTERNAL_STORAGE
    var photosAllowed by remember { mutableStateOf(ContextCompat.checkSelfPermission(context, photoPermission) == PackageManager.PERMISSION_GRANTED) }
    val askForPhotos = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { photosAllowed = it }
    var textsAllowed by remember { mutableStateOf(ContextCompat.checkSelfPermission(context, Manifest.permission.SEND_SMS) == PackageManager.PERMISSION_GRANTED) }
    val askForTexts = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { textsAllowed = it }
    var calendarAllowed by remember { mutableStateOf(ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CALENDAR) == PackageManager.PERMISSION_GRANTED) }
    val askForCalendar = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { calendarAllowed = it }
    SettingsGroup(stringResource(R.string.settings_group_notifications)) {
        SettingsSwitchRow(
            icon = Icons.Filled.Notifications,
            title = stringResource(R.string.settings_forward_notifications),
            supporting = stringResource(R.string.settings_forward_notifications_hint),
            checked = state.preferences.forwardNotifications,
            onCheckedChange = actions::onForwardNotificationsChanged,
        )
        SettingsSwitchRow(
            icon = Icons.Filled.Watch,
            title = stringResource(R.string.settings_connection_alerts),
            supporting = stringResource(R.string.settings_connection_alerts_hint),
            checked = state.preferences.watchConnectionAlerts,
            onCheckedChange = actions::onWatchConnectionAlertsChanged,
        )
        if (state.preferences.forwardNotifications) {
            SettingsRow(
                icon = Icons.Filled.Apps,
                title = stringResource(R.string.settings_notification_apps),
                supporting = stringResource(R.string.settings_notification_apps_hint),
                onClick = onOpenNotificationApps,
            )
            if (!photosAllowed) {
                SettingsRow(
                    icon = Icons.Filled.PhotoLibrary,
                    title = stringResource(R.string.settings_notification_photos),
                    supporting = stringResource(R.string.settings_notification_photos_hint),
                    onClick = { askForPhotos.launch(photoPermission) },
                )
            }
            if (!calendarAllowed) {
                SettingsRow(
                    icon = Icons.Filled.CalendarMonth,
                    title = stringResource(R.string.settings_calendar_events),
                    supporting = stringResource(R.string.settings_calendar_events_hint),
                    onClick = { askForCalendar.launch(Manifest.permission.READ_CALENDAR) },
                )
            }
            if (!textsAllowed) {
                SettingsRow(
                    icon = Icons.Filled.Sms,
                    title = stringResource(R.string.settings_text_replies),
                    supporting = stringResource(R.string.settings_text_replies_hint),
                    onClick = { askForTexts.launch(Manifest.permission.SEND_SMS) },
                )
            }
            SettingsRow(
                icon = Icons.Filled.NotificationsActive,
                title = stringResource(R.string.settings_notification_access),
                supporting = stringResource(R.string.settings_notification_access_hint),
                onClick = {
                    context.startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                },
            )
        }
    }
}
