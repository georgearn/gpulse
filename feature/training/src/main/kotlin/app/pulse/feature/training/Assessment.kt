package app.pulse.feature.training

import app.pulse.core.model.Activity
import app.pulse.core.model.SportGroup

/** How a figure stands: good, acceptable, worth working on, or only context that carries no verdict. */
internal enum class Rating { Good, Ok, Improve, Info }

internal enum class StatKind {
    Cadence, GroundContact, VerticalOscillation, VerticalRatio, StrideLength,
    AerobicEffect, IntensityMix, PaceVsRecent, LoadVsRecent,
}

/** One assessed figure. [value] is in the unit the kind implies; for the comparisons with recent workouts it is the change as a fraction. */
internal data class Assessed(val kind: StatKind, val value: Double, val rating: Rating)

/*
 * Guide values. Garmin grades cadence, ground contact time, vertical oscillation and vertical ratio in five colour zones
 * that cover percentiles of runners: purple and blue (the better runners) count here as good, green (the middle) as ok,
 * orange and red as needing work. The cut-offs are those of the Forerunner 970 manual for cadence and ground contact
 * time, and the manuals' chest-sensor ranges for vertical oscillation and ratio; they differ a little by device and
 * sensor position. The training effect bands follow Garmin's 0 to 5 scale.
 */
private const val CADENCE_GOOD = 174.0
private const val CADENCE_OK = 163.0
private const val CONTACT_GOOD_MS = 248.0
private const val CONTACT_OK_MS = 277.0
private const val OSCILLATION_GOOD_CM = 8.1
private const val OSCILLATION_OK_CM = 9.9
private const val RATIO_GOOD = 7.4
private const val RATIO_OK = 8.6
private const val EFFECT_GOOD = 3.0
private const val EFFECT_OK = 2.0
private const val MIX_SHARE = 0.6
private const val MIN_MIX_SECONDS = 600.0
private const val PACE_CHANGE = 0.03
private const val LOAD_CHANGE = 0.5
private const val MIN_RECENT = 3

private fun lowerIsBetter(value: Double, good: Double, ok: Double) = when {
    value <= good -> Rating.Good
    value <= ok -> Rating.Ok
    else -> Rating.Improve
}

private fun higherIsBetter(value: Double, good: Double, ok: Double) = when {
    value >= good -> Rating.Good
    value >= ok -> Rating.Ok
    else -> Rating.Improve
}

/**
 * Rates what the activity carries. [recent] are the workouts of the same sport before it, newest first; the comparisons
 * with them need at least three. The result is ordered with what needs work first, context last.
 */
internal fun assess(activity: Activity, recent: List<Activity>): List<Assessed> {
    val result = ArrayList<Assessed>()
    if (activity.sport == SportGroup.Running) {
        activity.averageCadence?.takeIf { it > 0 }?.let { result += Assessed(StatKind.Cadence, it, higherIsBetter(it, CADENCE_GOOD, CADENCE_OK)) }
        activity.groundContactMs?.takeIf { it > 0 }?.let { result += Assessed(StatKind.GroundContact, it, lowerIsBetter(it, CONTACT_GOOD_MS, CONTACT_OK_MS)) }
        activity.verticalOscillationCm?.takeIf { it > 0 }?.let { result += Assessed(StatKind.VerticalOscillation, it, lowerIsBetter(it, OSCILLATION_GOOD_CM, OSCILLATION_OK_CM)) }
        activity.verticalRatio?.takeIf { it > 0 }?.let { result += Assessed(StatKind.VerticalRatio, it, lowerIsBetter(it, RATIO_GOOD, RATIO_OK)) }
        activity.strideLengthCm?.takeIf { it > 0 }?.let { result += Assessed(StatKind.StrideLength, it, Rating.Info) }
    }
    activity.aerobicEffect?.takeIf { it > 0 }?.let {
        result += Assessed(StatKind.AerobicEffect, it, if (it >= EFFECT_GOOD) Rating.Good else if (it >= EFFECT_OK) Rating.Ok else Rating.Info)
    }
    val zones = activity.heartRateZoneSeconds
    if (zones.size == ZONES && zones.sum() >= MIN_MIX_SECONDS) {
        val total = zones.sum()
        val easy = (zones[0] + zones[1]) / total
        val hard = (zones[3] + zones[4]) / total
        result += when {
            easy >= MIX_SHARE -> Assessed(StatKind.IntensityMix, easy, Rating.Good)
            hard >= MIX_SHARE -> Assessed(StatKind.IntensityMix, -hard, Rating.Ok)
            else -> Assessed(StatKind.IntensityMix, easy, Rating.Info)
        }
    }
    if (recent.size >= MIN_RECENT) {
        val speeds = recent.mapNotNull { it.averageSpeed }
        val speed = activity.averageSpeed
        if (speed != null && speeds.size >= MIN_RECENT) {
            val change = speed / speeds.average() - 1
            result += Assessed(StatKind.PaceVsRecent, change, if (change >= PACE_CHANGE) Rating.Good else if (change <= -PACE_CHANGE) Rating.Info else Rating.Ok)
        }
        val loads = recent.mapNotNull { it.trainingLoad }
        val load = activity.trainingLoad
        if (load != null && loads.size >= MIN_RECENT) {
            val change = load / loads.average() - 1
            result += Assessed(StatKind.LoadVsRecent, change, if (kotlin.math.abs(change) >= LOAD_CHANGE) Rating.Info else Rating.Ok)
        }
    }
    return result.sortedBy { it.rating.rank() }
}

/** What needs work first, then what is acceptable, then what is good, then context. */
private fun Rating.rank(): Int = when (this) {
    Rating.Improve -> 0
    Rating.Ok -> 1
    Rating.Good -> 2
    Rating.Info -> 3
}

private const val ZONES = 5
