package app.pulse.core.designsystem.format

import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.res.stringResource
import app.pulse.core.designsystem.R
import app.pulse.core.model.UnitSystem

/** The unit system in force: the user's choice, or else the one the Garmin account uses. Provided once by the app. */
val LocalUnits = staticCompositionLocalOf { UnitSystem.Metric }

private const val METERS_PER_MILE = 1_609.344
private const val FEET_PER_METER = 3.28084
private const val POUNDS_PER_KG = 2.20462
private const val MILE_PER_KM = METERS_PER_MILE / 1_000.0

/** Distance with its unit, to two decimals. */
@Composable
fun formatDistance(meters: Double, digits: Int = 2): String = when (LocalUnits.current) {
    UnitSystem.Metric -> stringResource(R.string.format_distance_km, formatDecimal(meters / 1_000.0, digits))
    UnitSystem.Imperial -> stringResource(R.string.format_distance_mi, formatDecimal(meters / METERS_PER_MILE, digits))
}

/** Pace for a distance of one kilometre, shown per mile when the account uses imperial units. */
@Composable
fun formatPaceWithUnit(secondsPerKm: Int): String = when (LocalUnits.current) {
    UnitSystem.Metric -> stringResource(R.string.format_pace_km, formatPace(secondsPerKm))
    UnitSystem.Imperial -> stringResource(R.string.format_pace_mi, formatPace((secondsPerKm * MILE_PER_KM).toInt()))
}

@Composable
fun formatWeight(kg: Double): String = when (LocalUnits.current) {
    UnitSystem.Metric -> stringResource(R.string.format_weight_kg, formatDecimal(kg, 1))
    UnitSystem.Imperial -> stringResource(R.string.format_weight_lb, formatDecimal(kg * POUNDS_PER_KG, 1))
}

@Composable
fun formatElevation(meters: Double): String = when (LocalUnits.current) {
    UnitSystem.Metric -> stringResource(R.string.format_elevation_m, formatNumber(meters.toInt()))
    UnitSystem.Imperial -> stringResource(R.string.format_elevation_ft, formatNumber((meters * FEET_PER_METER).toInt()))
}

/** Seconds as `1h 05m` from an hour up and `45m` below it. */
@Composable
fun formatDuration(totalSeconds: Int): String =
    if (totalSeconds >= 3_600) formatHoursMinutes(totalSeconds) else stringResource(R.string.format_minutes, totalSeconds / 60)

private const val MPS_TO_KMH = 3.6
private const val MPS_TO_MPH = 2.23694

/** Speed from metres per second, in km/h or mph. */
@Composable
fun formatSpeed(metersPerSecond: Double): String = when (LocalUnits.current) {
    UnitSystem.Metric -> stringResource(R.string.format_speed_kmh, formatDecimal(metersPerSecond * MPS_TO_KMH, 1))
    UnitSystem.Imperial -> stringResource(R.string.format_speed_mph, formatDecimal(metersPerSecond * MPS_TO_MPH, 1))
}
