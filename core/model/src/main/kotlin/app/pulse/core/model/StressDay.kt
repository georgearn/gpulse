package app.pulse.core.model

/** One stress reading: the minute of the day it was taken and its level, 0 to 100. */
data class StressSample(val minuteOfDay: Int, val level: Int)

/**
 * A day's stress as Garmin Connect shows it: the readings through the day and the time spent in each band.
 * Bands: rest 0-25, low 26-50, medium 51-75, high 76-100.
 */
data class StressDay(
    val samples: List<StressSample>,
    val restMinutes: Int,
    val lowMinutes: Int,
    val mediumMinutes: Int,
    val highMinutes: Int,
) {
    val measuredMinutes: Int get() = restMinutes + lowMinutes + mediumMinutes + highMinutes
    val average: Int? get() = samples.map { it.level }.average().takeIf { !it.isNaN() }?.toInt()

    companion object {
        const val REST_MAX = 25
        const val LOW_MAX = 50
        const val MEDIUM_MAX = 75

        fun band(level: Int): StressBand = when {
            level <= REST_MAX -> StressBand.Rest
            level <= LOW_MAX -> StressBand.Low
            level <= MEDIUM_MAX -> StressBand.Medium
            else -> StressBand.High
        }
    }
}

enum class StressBand { Rest, Low, Medium, High }
