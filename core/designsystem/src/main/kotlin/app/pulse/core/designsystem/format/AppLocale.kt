package app.pulse.core.designsystem.format

import androidx.compose.runtime.Composable
import androidx.compose.runtime.ProvidableCompositionLocal
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.platform.LocalConfiguration
import java.util.Locale

/** The language the user chose for the app; null means "follow the activity configuration". */
val LocalAppLocale: ProvidableCompositionLocal<Locale?> = compositionLocalOf { null }

/** Locale for dates, month names and numbers: the app language, not whatever the phone happens to use. */
@Composable
fun appLocale(): Locale = LocalAppLocale.current ?: LocalConfiguration.current.locales[0]
