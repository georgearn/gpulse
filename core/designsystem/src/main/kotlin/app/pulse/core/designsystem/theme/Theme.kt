package app.pulse.core.designsystem.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.ui.Modifier
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import app.pulse.core.model.ColorPalette

@Composable
fun PulseTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    palette: ColorPalette = ColorPalette.GConnect,
    content: @Composable () -> Unit,
) {
    val colorScheme = when {
        palette == ColorPalette.MaterialYou -> {
            val context = LocalContext.current
            if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        }
        palette == ColorPalette.Pulse -> if (darkTheme) PulseDarkColors else PulseLightColors
        darkTheme -> GConnectDarkColors
        else -> GConnectLightColors
    }
    val accent = if (palette == ColorPalette.GConnect) AccentColors(CandyBlue, Color.Black) else AccentColors(colorScheme.primary, colorScheme.onPrimary)
    CompositionLocalProvider(
        LocalAccent provides accent,
        LocalMetricColors provides when {
            palette == ColorPalette.Pulse -> if (darkTheme) PulseDarkMetricColors else PulseLightMetricColors
            darkTheme -> GConnectDarkMetricColors
            else -> GConnectLightMetricColors
        },
    ) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = PulseTypography,
            shapes = PulseShapes,
        ) {
            // Paints the app background and sets the default text colour, so a screen outside a Scaffold (setup) is readable too.
            Surface(
                modifier = Modifier.fillMaxSize(),
                color = MaterialTheme.colorScheme.background,
                contentColor = MaterialTheme.colorScheme.onBackground,
                content = content,
            )
        }
    }
}
