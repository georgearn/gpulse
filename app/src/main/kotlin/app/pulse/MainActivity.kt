package app.pulse

import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalConfiguration
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.pulse.core.designsystem.format.LocalAppLocale
import app.pulse.core.designsystem.theme.PulseTheme
import app.pulse.core.model.ThemeMode
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import app.pulse.sync.FOREGROUND_SYNC_MINUTES
import app.pulse.sync.canSyncWatch
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.Locale

private const val MILLIS_PER_MINUTE = 60_000L

/** Intent extra naming the workout to open, set by the new-activity notification. */
internal const val EXTRA_OPEN_WORKOUT = "app.pulse.OPEN_WORKOUT"

/** Intent extra that makes the app open the watch screen, set by the watch battery notifications. */
internal const val EXTRA_OPEN_WATCH = "app.pulse.OPEN_WATCH"

/** Languages the interface strings are actually translated into. */
private val TRANSLATED_LANGUAGES = setOf("en")

@AndroidEntryPoint
class MainActivity : AppCompatActivity() {

    private val viewModel: MainViewModel by viewModels()

    /** The workout a tapped "new activity" notification asked for, until the app has opened it. */
    private var workoutToOpen by mutableStateOf<String?>(null)

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        workoutToOpen = launchTarget(intent) ?: workoutToOpen
    }

    /** What a tapped notification asked for: "workout:<id>" or "watch", null for an ordinary start. */
    private fun launchTarget(intent: Intent?): String? =
        intent?.getStringExtra(EXTRA_OPEN_WORKOUT)?.let { "workout:$it" }
            ?: if (intent?.getBooleanExtra(EXTRA_OPEN_WATCH, false) == true) "watch" else null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        workoutToOpen = launchTarget(intent)
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                while (true) {
                    if (canSyncWatch()) viewModel.syncIfEnabled()
                    delay(FOREGROUND_SYNC_MINUTES * MILLIS_PER_MINUTE)
                }
            }
        }
        setContent {
            val preferences by viewModel.preferences.collectAsStateWithLifecycle()
            val darkTheme = when (preferences.themeMode) {
                ThemeMode.System -> isSystemInDarkTheme()
                ThemeMode.Light -> false
                ThemeMode.Dark -> true
            }
            DisposableEffect(darkTheme) {
                enableEdgeToEdge(
                    statusBarStyle = SystemBarStyle.auto(Color.TRANSPARENT, Color.TRANSPARENT) { darkTheme },
                    navigationBarStyle = SystemBarStyle.auto(Color.TRANSPARENT, Color.TRANSPARENT) { darkTheme },
                )
                onDispose {}
            }
            val systemLocale = LocalConfiguration.current.locales[0]
            val locale = remember(preferences.languageTag, systemLocale) {
                when {
                    preferences.languageTag.isNotEmpty() -> Locale.forLanguageTag(preferences.languageTag)
                    // No translation for the phone's language yet, so dates stay English like the rest of the interface.
                    systemLocale.language in TRANSLATED_LANGUAGES -> systemLocale
                    else -> Locale.ENGLISH
                }
            }
            CompositionLocalProvider(LocalAppLocale provides locale) {
                PulseTheme(darkTheme = darkTheme, dynamicColor = preferences.useDynamicColor, materialPalette = preferences.materialPalette) {
                    PulseApp(launchTarget = workoutToOpen, onLaunched = { workoutToOpen = null })
                }
            }
        }
    }
}
