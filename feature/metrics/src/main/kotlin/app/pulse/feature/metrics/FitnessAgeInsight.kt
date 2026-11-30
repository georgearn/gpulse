package app.pulse.feature.metrics

import app.pulse.core.model.FitnessAge
import app.pulse.core.model.FitnessAgeFactor
import kotlin.math.abs

/** One measurement a driver is made of, as it was and as it is now. */
internal class FactorChange(val key: String, val from: Double?, val to: Double?)

/**
 * What one component Garmin builds the fitness age from did between two readings. [effect] is in years: positive made
 * the fitness age older, negative made it younger.
 */
internal class FitnessDriver(val key: String, val changes: List<FactorChange>, val effect: Double)

/**
 * The move of the fitness age between two readings and what it came from. [other] is whatever the components do not
 * explain, for example getting a year older. [explainable] is false when only the previous value is known, so there is
 * a move but nothing to attribute it to.
 */
internal class FitnessAgeChange(
    val from: FitnessAge,
    val to: FitnessAge,
    val drivers: List<FitnessDriver>,
    val other: Double,
    val explainable: Boolean = true,
) {
    val delta: Double get() = to.fitnessAge - from.fitnessAge
}

private const val NOTICEABLE_YEARS = 0.05

/** Vigorous days and vigorous minutes are one component to Garmin: they carry the same fitness age at target. */
internal const val VIGOROUS = "vigorous"
private val VIGOROUS_KEYS = setOf("vigorousDaysAvg", "vigorousMinutesAvg")

private fun componentOf(key: String) = if (key in VIGOROUS_KEYS) VIGOROUS else key

/**
 * Compares the newest reading with the one before it. Garmin gives, for each component, the fitness age you would have
 * with it at its target; the gap to the real fitness age is what the component costs you. A component's effect is how
 * that cost moved between the two readings, so "less vigorous time, older by 0.4" is its cost rising by 0.4.
 *
 * With only one reading, the previous fitness age Garmin reports gives the move itself but no attribution.
 */
internal fun fitnessAgeChange(history: List<FitnessAge>): FitnessAgeChange? {
    val readings = history.filter { it.date != null }.sortedBy { it.date }
    val to = readings.lastOrNull() ?: return null
    if (readings.size < 2) {
        val previous = to.previousAge ?: return null
        return FitnessAgeChange(FitnessAge(null, previous, to.chronologicalAge, to.achievableAge, null, emptyList()), to, emptyList(), 0.0, explainable = false)
    }
    val from = readings[readings.lastIndex - 1]
    val before = from.factors.groupBy { componentOf(it.key) }
    val drivers = to.factors.groupBy { componentOf(it.key) }.mapNotNull { (component, now) ->
        val then = before[component] ?: return@mapNotNull null
        val costNow = now.firstNotNullOfOrNull { it.potentialAge }?.let { to.fitnessAge - it } ?: return@mapNotNull null
        val costThen = then.firstNotNullOfOrNull { it.potentialAge }?.let { from.fitnessAge - it } ?: return@mapNotNull null
        FitnessDriver(component, changesOf(now, then), costNow - costThen)
    }.filter { abs(it.effect) >= NOTICEABLE_YEARS }.sortedByDescending { abs(it.effect) }
    val explained = drivers.sumOf { it.effect }
    return FitnessAgeChange(from, to, drivers, (to.fitnessAge - from.fitnessAge) - explained)
}

private fun changesOf(now: List<FitnessAgeFactor>, then: List<FitnessAgeFactor>): List<FactorChange> {
    val earlier = then.associateBy { it.key }
    return now.map { FactorChange(it.key, earlier[it.key]?.value, it.value) }
}
