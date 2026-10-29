package app.pulse.core.watch.fit

import kotlin.math.roundToInt

/**
 * Pace as if the run had been on flat ground: climbs count as extra distance and descents as less, using the energy
 * cost of running on a slope that Minetti measured (the same idea Garmin's grade-adjusted pace is built on). Garmin's own
 * figure uses its own tuning, so this is close but not identical.
 */
object GradeAdjustedPace {
    private const val SMOOTHING = 5
    private const val GRADE_WINDOW = 10
    private const val MAX_GRADE = 0.3
    private const val MAX_STEP_SECONDS = 10L
    private const val MIN_RECORDS = 30
    private const val FLAT_COST = 3.6

    fun averageSecondsPerKm(records: List<ActivityRecord>): Int? {
        val usable = records.filter { it.altitudeMeters != null && it.distanceMeters != null }
        if (usable.size < MIN_RECORDS) return null
        val altitude = usable.indices.map { index ->
            val from = maxOf(0, index - SMOOTHING / 2)
            val to = minOf(usable.lastIndex, index + SMOOTHING / 2)
            (from..to).map { usable[it].altitudeMeters!! }.average()
        }
        var adjustedMeters = 0.0
        var seconds = 0.0
        for (index in 1 until usable.size) {
            val step = usable[index].distanceMeters!! - usable[index - 1].distanceMeters!!
            val time = usable[index].epochSeconds - usable[index - 1].epochSeconds
            if (step <= 0 || time <= 0 || time > MAX_STEP_SECONDS) continue
            val back = maxOf(0, index - GRADE_WINDOW)
            val run = usable[index].distanceMeters!! - usable[back].distanceMeters!!
            val grade = if (run > 0) ((altitude[index] - altitude[back]) / run).coerceIn(-MAX_GRADE, MAX_GRADE) else 0.0
            adjustedMeters += step * cost(grade) / FLAT_COST
            seconds += time
        }
        return if (adjustedMeters > 0) (seconds / adjustedMeters * 1_000).roundToInt() else null
    }

    /** Energy cost per kilogram and metre at a given grade (fraction, so 0.1 is 10 %). */
    private fun cost(grade: Double): Double {
        val g2 = grade * grade
        return 155.4 * g2 * g2 * grade - 30.4 * g2 * g2 - 43.3 * g2 * grade + 46.3 * g2 + 19.5 * grade + FLAT_COST
    }
}
