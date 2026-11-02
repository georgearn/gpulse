package app.pulse.feature.home

import app.pulse.core.data.repository.RefreshProblem
import app.pulse.core.model.Activity
import app.pulse.core.model.DaySummary
import app.pulse.core.model.FitnessAge
import app.pulse.core.model.HealthFeature
import app.pulse.core.model.HrvNight
import app.pulse.core.model.SleepNight
import app.pulse.core.model.SportGroup
import app.pulse.core.model.WeightEntry

internal sealed interface KeyBanner {
    data object Rejected : KeyBanner
    data class Expiring(val daysLeft: Int) : KeyBanner
}

internal data class WeekTotals(
    val sessions: Int,
    val seconds: Int,
    val meters: Double,
    val bySport: List<SportTotal>,
)

internal data class SportTotal(val sport: SportGroup, val sessions: Int, val seconds: Int, val meters: Double)

internal data class HomeUiState(
    val loaded: Boolean = false,
    val today: DaySummary? = null,
    /** Seven slots ending today; a day Garmin has no totals for is null. */
    val lastSeven: List<DaySummary?> = emptyList(),
    val intensityWeek: Int? = null,
    val intensityGoal: Int? = null,
    val features: Set<HealthFeature> = emptySet(),
    val sleep: SleepNight? = null,
    val weight: WeightEntry? = null,
    val weightChangeKg: Double? = null,
    val hrv: HrvNight? = null,
    val fitnessAge: FitnessAge? = null,
    val nutritionCalories: Int? = null,
    val week: WeekTotals? = null,
    val recent: List<Activity> = emptyList(),
    val keyBanner: KeyBanner? = null,
    val refreshing: Boolean = false,
    val lastUpdatedMillis: Long? = null,
    val problem: RefreshProblem? = null,
)
