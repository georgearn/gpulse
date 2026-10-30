package app.pulse

import android.app.Activity
import android.app.Application
import android.content.ComponentName
import android.os.Bundle
import app.pulse.core.data.repository.WatchNotificationRepository
import android.content.res.Resources
import android.service.notification.NotificationListenerService
import androidx.appcompat.app.AppCompatDelegate
import androidx.core.os.LocaleListCompat
import app.pulse.core.data.repository.UserPreferencesRepository
import app.pulse.sync.PulseNotificationListener
import app.pulse.sync.applyLiveLink
import app.pulse.sync.scheduleBackgroundSync
import dagger.hilt.android.HiltAndroidApp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltAndroidApp
class PulseApplication : Application() {

    @Inject
    lateinit var preferences: UserPreferencesRepository

    @Inject
    lateinit var watch: WatchNotificationRepository

    private val applicationScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    /** Activities that are on screen; the app is in front while there is at least one. */
    private var startedActivities = 0

    override fun onCreate() {
        super.onCreate()
        // As in the original app, the watch is told whenever the app comes to the front or leaves it.
        registerActivityLifecycleCallbacks(object : ActivityLifecycleCallbacks {
            override fun onActivityStarted(activity: Activity) {
                if (startedActivities++ == 0) applicationScope.launch { watch.appVisible(true) }
            }

            override fun onActivityStopped(activity: Activity) {
                // A rotation or a recreated activity does not count as leaving.
                if (--startedActivities == 0 && !activity.isChangingConfigurations) applicationScope.launch { watch.appVisible(false) }
            }

            override fun onActivityCreated(activity: Activity, savedInstanceState: Bundle?) = Unit
            override fun onActivityResumed(activity: Activity) = Unit
            override fun onActivityPaused(activity: Activity) = Unit
            override fun onActivitySaveInstanceState(activity: Activity, outState: Bundle) = Unit
            override fun onActivityDestroyed(activity: Activity) = Unit
        })
        app.pulse.core.model.MapConfig.token = BuildConfig.MAPBOX_TOKEN
        applicationScope.launch {
            preferences.preferences
                .map { it.forwardNotifications to it.autoSync }
                .distinctUntilChanged()
                .collect { (forward, autoSync) ->
                    // One connection stays open for notifications and for syncing, as in the original app; opening and
                    // closing a connection for every sync made the watch show the phone as dropping every few minutes.
                    applyLiveLink(this@PulseApplication, forward || autoSync)
                    // After an update Android can leave the listener unbound; asking again makes it deliver notifications.
                    if (forward) {
                        runCatching {
                            NotificationListenerService.requestRebind(ComponentName(this@PulseApplication, PulseNotificationListener::class.java))
                        }
                    }
                }
        }
        applicationScope.launch {
            preferences.preferences
                .map { it.archiveSyncedFiles }
                .distinctUntilChanged()
                .collect { enabled -> watch.setArchiveSyncedFiles(enabled) }
        }
        applicationScope.launch {
            preferences.preferences
                .map { it.autoSync }
                .distinctUntilChanged()
                .collect { enabled -> scheduleBackgroundSync(this@PulseApplication, enabled) }
        }
        applicationScope.launch {
            preferences.preferences
                .map { it.languageTag }
                .distinctUntilChanged()
                .collect { tag ->
                    val locales = when {
                        tag.isNotEmpty() -> LocaleListCompat.forLanguageTags(tag)
                        // Dates and month names follow the app locale, so an untranslated system language would
                        // put (say) Russian month names into an English interface; fall back to English then.
                        Resources.getSystem().configuration.locales[0].language in TRANSLATED_LANGUAGES ->
                            LocaleListCompat.getEmptyLocaleList()
                        else -> LocaleListCompat.forLanguageTags(FALLBACK_LANGUAGE)
                    }
                    AppCompatDelegate.setApplicationLocales(locales)
                }
        }
    }

    private companion object {
        /** Languages the interface strings are actually translated into. */
        val TRANSLATED_LANGUAGES = setOf("en")
        const val FALLBACK_LANGUAGE = "en"
    }
}
