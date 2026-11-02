package app.pulse

import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalConfiguration
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import app.pulse.core.designsystem.format.LocalAppLocale
import app.pulse.core.designsystem.format.LocalUnits
import app.pulse.core.designsystem.theme.PulseTheme
import app.pulse.core.model.ThemeMode
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.Locale

/** Intent extra set by the key reminder notification: open the Garmin connection screen. */
internal const val EXTRA_OPEN_CONNECTION = "app.pulse.OPEN_CONNECTION"

private const val FOREGROUND_REFRESH_CHECK_MILLIS = 15 * 60_000L

/** Languages the interface strings are actually translated into. */
private val TRANSLATED_LANGUAGES = setOf("en")

@AndroidEntryPoint
class MainActivity : AppCompatActivity() {

    private val viewModel: MainViewModel by viewModels()

    private var openConnection by mutableStateOf(false)

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        if (intent.getBooleanExtra(EXTRA_OPEN_CONNECTION, false)) openConnection = true
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        openConnection = intent?.getBooleanExtra(EXTRA_OPEN_CONNECTION, false) == true
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                while (true) {
                    viewModel.refreshIfStale()
                    delay(FOREGROUND_REFRESH_CHECK_MILLIS)
                }
            }
        }
        setContent {
            val loaded by viewModel.preferences.collectAsStateWithLifecycle()
            val units by viewModel.units.collectAsStateWithLifecycle()
            val preferences = loaded ?: return@setContent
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
            // Numbers and dates are formatted through the JVM default; it follows the app's language, not the phone's.
            Locale.setDefault(locale)
            CompositionLocalProvider(LocalAppLocale provides locale, LocalUnits provides units) {
                PulseTheme(darkTheme = darkTheme, palette = preferences.palette) {
                    PulseApp(
                        setupDone = preferences.setupDone,
                        openConnection = openConnection,
                        onConnectionOpened = { openConnection = false },
                    )
                }
            }
        }
    }
}
