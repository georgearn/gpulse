package app.pulse.core.designsystem.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

/** The colour that marks what is active or on: Candy Blue for GConnect, the palette's own primary for the others. */
@Immutable
data class AccentColors(val accent: Color, val onAccent: Color)

internal val LocalAccent = staticCompositionLocalOf { AccentColors(CandyBlue, Color.Black) }

val MaterialTheme.accent: Color
    @Composable
    @ReadOnlyComposable
    get() = LocalAccent.current.accent

val MaterialTheme.onAccent: Color
    @Composable
    @ReadOnlyComposable
    get() = LocalAccent.current.onAccent
