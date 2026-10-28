package app.pulse.core.model

enum class TrendMetric(val higherIsBetter: Boolean, val goal: Float?, val weekly: Boolean = true) {
    Steps(true, 10_000f),
    HeartRate(false, null),
    Stress(false, null),
    BodyBattery(true, null),
    Floors(true, 10f),
    Distance(true, null),
    Calories(true, null),
    Intensity(true, null),
    Respiration(false, null),
    PulseOx(true, null),
    Weight(false, null),
    Hydration(true, 2_500f),

    /** VO2 max has no day-by-day history on the phone, so it shows its value without weekly bars. */
    Vo2Max(true, null, weekly = false),
}

/** The lowest, highest and mean reading of one day, for the metrics the watch samples through the day. */
data class DayRange(val low: Int, val high: Int, val average: Int)

data class MetricTrend(
    val metric: TrendMetric,
    val values: List<Float>,
    val average: Float,
    val bestIndex: Int,
    val worstIndex: Int,
    val goalReachedDays: Int,
    val changeVersusLastWeekPercent: Int,
    /** For each of the seven days (oldest first) the spread of its readings, null for a day without any; empty for metrics that have none. */
    val ranges: List<DayRange?> = emptyList(),
    /** The same spread for the seven days before, to compare the week with the last one. */
    val previousRanges: List<DayRange?> = emptyList(),
)
