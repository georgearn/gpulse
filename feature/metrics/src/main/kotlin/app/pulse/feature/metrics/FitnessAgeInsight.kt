package app.pulse.feature.metrics

import app.pulse.core.model.FitnessAge
import kotlin.math.abs

/**
 * What one thing Garmin builds the fitness age from did between two readings. [effect] is in years: positive made the
 * fitness age older, negative made it younger.
 */
internal class FitnessDriver(val key: String, val from: Double?, val to: Double?, val effect: Double)

/**
 * The move of the fitness age between two readings and what it came from. [other] is whatever the factors do not
 * explain, for example getting a year older.
 */
internal class FitnessAgeChange(val from: FitnessAge, val to: FitnessAge, val drivers: List<FitnessDriver>, val other: Double) {
    val delta: Double get() = to.fitnessAge - from.fitnessAge
}

private const val NOTICEABLE_YEARS = 0.05

/**
 * Compares the newest reading with the one before it. Garmin gives, for each factor, the fitness age you would have with
 * that factor at its target; the gap to the real fitness age is what the factor costs you. A factor's effect is how that
 * cost moved between the two readings, so "less vigorous time, worse by 0.4" is the cost rising by 0.4.
 */
internal fun fitnessAgeChange(history: List<FitnessAge>): FitnessAgeChange? {
    val readings = history.filter { it.date != null }.sortedBy { it.date }
    if (readings.size < 2) return null
    val to = readings.last()
    val from = readings[readings.lastIndex - 1]
    val before = from.factors.associateBy { it.key }
    val drivers = to.factors.mapNotNull { now ->
        val then = before[now.key] ?: return@mapNotNull null
        val costNow = now.potentialAge?.let { to.fitnessAge - it } ?: return@mapNotNull null
        val costThen = then.potentialAge?.let { from.fitnessAge - it } ?: return@mapNotNull null
        FitnessDriver(now.key, then.value, now.value, costNow - costThen)
    }.filter { abs(it.effect) >= NOTICEABLE_YEARS }.sortedByDescending { abs(it.effect) }
    val explained = drivers.sumOf { it.effect }
    return FitnessAgeChange(from, to, drivers, (to.fitnessAge - from.fitnessAge) - explained)
}
