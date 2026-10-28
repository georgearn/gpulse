package app.pulse.core.designsystem.format

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import app.pulse.core.designsystem.R
import java.text.NumberFormat
import java.util.Locale

fun formatNumber(value: Int): String = NumberFormat.getIntegerInstance().format(value)

fun formatDecimal(value: Double, digits: Int = 1): String =
    String.format(Locale.getDefault(), "%.${digits}f", value)

fun formatClock(totalSeconds: Int): String {
    val hours = totalSeconds / 3_600
    val minutes = (totalSeconds % 3_600) / 60
    val seconds = totalSeconds % 60
    return if (hours > 0) {
        String.format(Locale.getDefault(), "%d:%02d:%02d", hours, minutes, seconds)
    } else {
        String.format(Locale.getDefault(), "%02d:%02d", minutes, seconds)
    }
}

@Composable
fun formatHoursMinutes(totalSeconds: Int): String =
    stringResource(R.string.format_hours_minutes, totalSeconds / 3_600, (totalSeconds % 3_600) / 60)

@Composable
fun formatDistanceKm(meters: Int): String =
    stringResource(R.string.format_distance_km, formatDecimal(meters / 1_000.0, 2))

fun formatPace(secondsPerKm: Int): String =
    String.format(Locale.getDefault(), "%d:%02d", secondsPerKm / 60, secondsPerKm % 60)
