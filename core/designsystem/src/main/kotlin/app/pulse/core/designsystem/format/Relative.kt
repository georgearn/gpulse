package app.pulse.core.designsystem.format

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import app.pulse.core.designsystem.R

private const val MILLIS_PER_MINUTE = 60_000L
private const val MINUTES_PER_HOUR = 60L
private const val MINUTES_PER_DAY = 1_440L

/**
 * How long ago a moment was, in the app's own language. Android's relative-time helper follows the phone's language and
 * would put (say) Russian next to an English interface.
 */
@Composable
fun formatAgo(millis: Long, now: Long = System.currentTimeMillis()): String {
    val minutes = ((now - millis) / MILLIS_PER_MINUTE).coerceAtLeast(0)
    return when {
        minutes < 1 -> stringResource(R.string.ago_now)
        minutes < MINUTES_PER_HOUR -> stringResource(R.string.ago_minutes, minutes.toInt())
        minutes < MINUTES_PER_DAY -> stringResource(R.string.ago_hours, (minutes / MINUTES_PER_HOUR).toInt())
        else -> stringResource(R.string.ago_days, (minutes / MINUTES_PER_DAY).toInt())
    }
}
