package app.pulse.feature.settings

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.core.graphics.drawable.toBitmap
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.pulse.core.data.repository.UserPreferencesRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

internal data class NotificationApp(val label: String, val packageName: String, val icon: ImageBitmap, val allowed: Boolean)

@HiltViewModel
internal class NotificationAppsViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    private val preferences: UserPreferencesRepository,
) : ViewModel() {

    private val installed = flow { emit(loadApps()) }.flowOn(Dispatchers.IO)

    val apps: StateFlow<List<NotificationApp>?> = combine(installed, preferences.preferences) { all, prefs ->
        all.map { NotificationApp(it.label, it.packageName, it.icon, it.packageName !in prefs.blockedNotificationApps) }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), null)

    fun setAllowed(app: NotificationApp, allowed: Boolean) {
        viewModelScope.launch { preferences.setNotificationAppBlocked(app.packageName, blocked = !allowed) }
    }

    /** Blocks every listed app, or allows them all again. */
    fun setAllAllowed(allowed: Boolean) {
        val packages = apps.value.orEmpty().map { it.packageName }.toSet()
        viewModelScope.launch { preferences.setNotificationAppsBlocked(packages, blocked = !allowed) }
    }

    private class Installed(val label: String, val packageName: String, val icon: ImageBitmap)

    /** Apps with a launcher icon, which is nearly everything that posts notifications a person cares about. */
    private fun loadApps(): List<Installed> {
        val manager = context.packageManager
        val launcher = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        return manager.queryIntentActivities(launcher, PackageManager.MATCH_ALL)
            .map { it.activityInfo.applicationInfo }
            .distinctBy { it.packageName }
            .filter { it.packageName != context.packageName }
            .map { info ->
                Installed(
                    label = manager.getApplicationLabel(info).toString(),
                    packageName = info.packageName,
                    icon = manager.getApplicationIcon(info).toBitmap(ICON_SIZE, ICON_SIZE).asImageBitmap(),
                )
            }
            .sortedBy { it.label.lowercase() }
    }

    private companion object {
        const val STOP_TIMEOUT_MS = 5_000L
        const val ICON_SIZE = 96
    }
}
