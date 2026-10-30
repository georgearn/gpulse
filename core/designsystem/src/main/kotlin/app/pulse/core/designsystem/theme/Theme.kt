package app.pulse.core.designsystem.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalContext
import app.pulse.core.model.ColorPalette

@Composable
fun PulseTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    palette: ColorPalette = ColorPalette.Pulse,
    content: @Composable () -> Unit,
) {
    val colorScheme = when {
        palette == ColorPalette.MaterialYou -> {
            val context = LocalContext.current
            if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        }
        palette == ColorPalette.Teal -> if (darkTheme) TealDarkColors else TealLightColors
        darkTheme -> DarkColors
        else -> LightColors
    }
    CompositionLocalProvider(
        LocalMetricColors provides when {
            palette == ColorPalette.Teal -> if (darkTheme) TealDarkMetricColors else TealLightMetricColors
            darkTheme -> DarkMetricColors
            else -> LightMetricColors
        },
    ) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = PulseTypography,
            shapes = PulseShapes,
            content = content,
        )
    }
}
