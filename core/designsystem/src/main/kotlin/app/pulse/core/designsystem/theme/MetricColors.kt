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
    val stress: Color,
    val breathing: Color,
    val hrv: Color,
    val weight: Color,
    val hydration: Color,
    val nutrition: Color,
    val fitnessAge: Color,
)

internal val GConnectLightMetricColors = MetricColors(
    steps = Color(0xFF1A8CB8),
    heartRate = Color(0xFFD7332A),
    sleep = Color(0xFF5B5BD6),
    battery = Color(0xFFB8730F),
    fitness = Color(0xFF000000),
    success = Color(0xFF1B8E6B),
    warning = Color(0xFFB8730F),
    stress = Color(0xFFE08A00),
    breathing = Color(0xFF0097A7),
    hrv = Color(0xFF8E44AD),
    weight = Color(0xFF2E7D32),
    hydration = Color(0xFF1E88E5),
    nutrition = Color(0xFFD81B60),
    fitnessAge = Color(0xFF00796B),
)

internal val GConnectDarkMetricColors = MetricColors(
    steps = Color(0xFF6DCFF6),
    heartRate = Color(0xFFFF8A80),
    sleep = Color(0xFFC0C1FF),
    battery = Color(0xFFF2BD6A),
    fitness = Color(0xFFFFFFFF),
    success = Color(0xFF5FD8B0),
    warning = Color(0xFFF2BD6A),
    stress = Color(0xFFFFB74D),
    breathing = Color(0xFF4DD0E1),
    hrv = Color(0xFFCE93D8),
    weight = Color(0xFF81C784),
    hydration = Color(0xFF64B5F6),
    nutrition = Color(0xFFF48FB1),
    fitnessAge = Color(0xFF4DB6AC),
)

internal val LocalMetricColors = staticCompositionLocalOf { GConnectLightMetricColors }

val MaterialTheme.metricColors: MetricColors
    @Composable
    @ReadOnlyComposable
    get() = LocalMetricColors.current
