package app.pulse.core.model

/** One body battery reading: the minute of the day it was taken and the level, 0 to 100. */
data class BatterySample(val minuteOfDay: Int, val level: Int)

/**
 * A day's body battery as Garmin Connect shows it: the curve through the day, the level now, the highest and lowest
 * point, and how much it charged and drained in total.
 */
data class BodyBatteryDay(val samples: List<BatterySample>) {
    val current: Int? get() = samples.lastOrNull()?.level
    val high: Int? get() = samples.maxOfOrNull { it.level }
    val low: Int? get() = samples.minOfOrNull { it.level }

    /** Sum of every rise between one reading and the next. */
    val charged: Int get() = samples.zipWithNext { a, b -> (b.level - a.level).coerceAtLeast(0) }.sum()

    /** Sum of every fall between one reading and the next, as a positive number. */
    val drained: Int get() = samples.zipWithNext { a, b -> (a.level - b.level).coerceAtLeast(0) }.sum()

    companion object {
        /** Garmin's labels: very low 0-25, low 26-50, medium 51-75, high 76-100. */
        fun levelOf(level: Int): BatteryLevel = when {
            level <= 25 -> BatteryLevel.VeryLow
            level <= 50 -> BatteryLevel.Low
            level <= 75 -> BatteryLevel.Medium
            else -> BatteryLevel.High
        }
    }
}

enum class BatteryLevel { VeryLow, Low, Medium, High }
