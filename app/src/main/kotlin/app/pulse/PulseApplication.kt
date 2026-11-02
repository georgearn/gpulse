package app.pulse

import android.app.Application
import android.content.res.Resources
import androidx.appcompat.app.AppCompatDelegate
import androidx.core.os.LocaleListCompat
import app.pulse.core.data.repository.UserPreferencesRepository
import app.pulse.work.scheduleBackgroundWork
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

    private val applicationScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    override fun onCreate() {
        super.onCreate()
        scheduleBackgroundWork(this)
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
