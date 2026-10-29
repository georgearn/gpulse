package app.pulse.core.data.repository

import java.time.LocalDate
import kotlin.math.roundToInt

/**
 * Fitness age between the figures the watch reports. Garmin works the real one out on its servers, and the watch only
 * says the number when it changes, so the newest real figure (from the watch's alert or the Garmin export) is the
 * anchor, and the estimate follows how the resting heart rate has moved since: a lower resting rate than around the
 * anchor date lowers it, a higher one raises it. The move is small and capped, because the real figure changes by a year
 * now and then. The next real figure becomes the new anchor, which replaces the estimate.
 */
internal object FitnessAgeEstimator {
    private const val WINDOW_DAYS = 28L
    private const val MIN_DAYS = 7
    private const val YEARS_PER_BPM = 0.25
    private const val MAX_MOVE_YEARS = 2.0

    fun estimate(points: List<RestingHeartRatePoint>, restingByDate: Map<LocalDate, Int>, today: LocalDate = LocalDate.now()): Int {
        val anchor = points.lastOrNull() ?: return 0
        val anchorDate = runCatching { LocalDate.parse(anchor.date) }.getOrNull() ?: return anchor.bpm
        val then = average(restingByDate, anchorDate)
        val now = average(restingByDate, today)
        if (then == null || now == null) return anchor.bpm
        val move = ((now - then) * YEARS_PER_BPM).coerceIn(-MAX_MOVE_YEARS, MAX_MOVE_YEARS)
        return (anchor.bpm + move).roundToInt()
    }

    /** Mean resting heart rate over the four weeks ending on [end], or null when there are too few days. */
    private fun average(byDate: Map<LocalDate, Int>, end: LocalDate): Double? {
        val values = (0 until WINDOW_DAYS).mapNotNull { byDate[end.minusDays(it)] }
        return values.takeIf { it.size >= MIN_DAYS }?.average()
    }
}
