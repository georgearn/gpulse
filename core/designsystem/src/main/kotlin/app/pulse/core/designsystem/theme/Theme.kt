package app.pulse.core.designsystem.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalContext

@Composable
fun PulseTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    dynamicColor: Boolean = false,
    materialPalette: Boolean = false,
    content: @Composable () -> Unit,
) {
    val colorScheme = when {
        dynamicColor -> {
            val context = LocalContext.current
            if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        }
        materialPalette -> if (darkTheme) MaterialDarkColors else MaterialLightColors
        darkTheme -> DarkColors
        else -> LightColors
    }
    CompositionLocalProvider(
        LocalMetricColors provides when {
            materialPalette -> if (darkTheme) MaterialDarkMetricColors else MaterialLightMetricColors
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
