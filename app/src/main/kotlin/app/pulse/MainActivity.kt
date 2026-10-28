package app.pulse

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

/** Languages the interface strings are actually translated into. */
private val TRANSLATED_LANGUAGES = setOf("en")

@AndroidEntryPoint
class MainActivity : AppCompatActivity() {

    private val viewModel: MainViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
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
                PulseTheme(darkTheme = darkTheme, dynamicColor = preferences.useDynamicColor) {
                    PulseApp()
                }
            }
        }
    }
}
