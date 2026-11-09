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
import java.time.LocalDate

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

/** The seven days of this week, Monday first, each with the sport of its first workout or null for a rest day. */
internal typealias WeekStrip = List<SportGroup?>

internal data class SportTotal(val sport: SportGroup, val sessions: Int, val seconds: Int, val meters: Double)

internal enum class HeroChart(val feature: HealthFeature?, val line: Boolean = false) {
    Steps(null),
    Calories(null),
    Intensity(null),
    Heart(HealthFeature.Heart, line = true),
    Stress(HealthFeature.Stress),
    Sleep(HealthFeature.Sleep),
    Breathing(HealthFeature.Breathing, line = true),
    Weight(HealthFeature.Weight, line = true),
    Hydration(HealthFeature.Hydration),
    BodyBattery(HealthFeature.BodyBattery, line = true),
}

/** One chart of the hero card: a value per day for the last two weeks, null where Garmin has none. */
internal class HeroChartData(val chart: HeroChart, val dates: List<LocalDate>, val values: List<Float?>)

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
    val weekStrip: WeekStrip = emptyList(),
    val recent: List<Activity> = emptyList(),
    val keyBanner: KeyBanner? = null,
    /** The blocks to show, in the user's order, without the ones switched off. */
    val blocks: List<String> = emptyList(),
    val charts: List<HeroChartData> = emptyList(),
    val refreshing: Boolean = false,
    val lastUpdatedMillis: Long? = null,
    val problem: RefreshProblem? = null,
)
