package app.pulse.core.designsystem.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

@Immutable
data class MetricColors(
    val steps: Color,
    val heartRate: Color,
    val sleep: Color,
    val battery: Color,
    val fitness: Color,
    val success: Color,
    val warning: Color,
)

internal val LightMetricColors = MetricColors(
    steps = Color(0xFF1B8E6B),
    heartRate = Color(0xFFC9402A),
    sleep = Color(0xFF5B5BD6),
    battery = Color(0xFFB8730F),
    fitness = Color(0xFF00695C),
    success = Color(0xFF1B8E6B),
    warning = Color(0xFFB8730F),
)

internal val DarkMetricColors = MetricColors(
    steps = Color(0xFF5FD8B0),
    heartRate = Color(0xFFFFB4A8),
    sleep = Color(0xFFC0C1FF),
    battery = Color(0xFFF2BD6A),
    fitness = Color(0xFF82D5C6),
    success = Color(0xFF5FD8B0),
    warning = Color(0xFFF2BD6A),
)

internal val LocalMetricColors = staticCompositionLocalOf { LightMetricColors }

val MaterialTheme.metricColors: MetricColors
    @Composable
    @ReadOnlyComposable
    get() = LocalMetricColors.current
