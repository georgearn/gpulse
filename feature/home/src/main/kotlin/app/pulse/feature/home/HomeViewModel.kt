package app.pulse.feature.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.pulse.core.data.repository.GarminRepository
import app.pulse.core.data.repository.RefreshProblem
import app.pulse.core.data.repository.UserPreferencesRepository
import app.pulse.core.model.Activity
import app.pulse.core.model.DaySummary
import app.pulse.core.model.UserPreferences
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import java.time.temporal.TemporalAdjusters
import javax.inject.Inject

@HiltViewModel
internal class HomeViewModel @Inject constructor(
    private val repository: GarminRepository,
    preferences: UserPreferencesRepository,
) : ViewModel() {

    private data class Health(val days: List<DaySummary>, val prefs: UserPreferences)

    val state: StateFlow<HomeUiState> = combine(
        combine(repository.days, preferences.preferences, ::Health),
        repository.activities,
        repository.sleep,
        combine(repository.weight, repository.hrv, repository.fitnessAge, repository.nutrition) { weight, hrv, fitness, food -> arrayOf(weight, hrv, fitness, food) },
        repository.status,
    ) { health, activities, sleep, extras, status ->
        val today = LocalDate.now()
        val prefs = health.prefs
        val byDate = health.days.associateBy { it.date }
        val monday = today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
        val weekDays = health.days.filter { !it.date.isBefore(monday) && !it.date.isAfter(today) }
        @Suppress("UNCHECKED_CAST")
        val weights = extras[0] as List<app.pulse.core.model.WeightEntry>
        @Suppress("UNCHECKED_CAST")
        val hrv = extras[1] as List<app.pulse.core.model.HrvNight>
        val fitness = extras[2] as app.pulse.core.model.FitnessAge?
        @Suppress("UNCHECKED_CAST")
        val food = extras[3] as List<app.pulse.core.model.NutritionDay>
        val shown = activities.filter { it.sport in prefs.sportGroups }
        val weekActivities = shown.filter { !it.startedAt.toLocalDate().isBefore(monday) }
        val dates = (CHART_DAYS - 1 downTo 0).map { today.minusDays(it.toLong()) }
        val nights = sleep.associateBy { it.date }
        var carried: Float? = weights.lastOrNull { it.date.isBefore(dates.first()) }?.kg?.toFloat()
        val weightByDate = weights.groupBy { it.date }.mapValues { (_, list) -> list.last().kg.toFloat() }
        fun series(chart: HeroChart): List<Float?> = dates.map { date ->
            val day = byDate[date]
            when (chart) {
                HeroChart.Steps -> day?.steps?.toFloat()
                HeroChart.Calories -> day?.caloriesTotal?.toFloat()
                HeroChart.Intensity -> day?.intensityMinutes?.toFloat()
                HeroChart.Heart -> day?.restingHeartRate?.toFloat()
                HeroChart.Stress -> day?.stressAverage?.toFloat()
                HeroChart.Breathing -> day?.respirationAverage?.toFloat()
                HeroChart.Hydration -> day?.hydrationMl?.takeIf { it > 0 }?.toFloat()
                HeroChart.Sleep -> nights[date]?.totalSeconds?.toFloat()
                // A weight holds until the next weighing, so the line runs through the days between them.
                HeroChart.Weight -> (weightByDate[date] ?: carried).also { carried = it }
            }
        }
        // The tiles below already chart every health feature, so the hero covers only the daily activity totals.
        val charts = HeroChart.entries
            .filter { it.feature == null }
            .map { HeroChartData(it, dates, series(it)) }
            .filter { it.values.any { value -> value != null } }
        HomeUiState(
            loaded = status.loaded,
            // Only today's own totals; a missing day shows as empty rather than yesterday's figures under today's name.
            today = byDate[today],
            lastSeven = (6 downTo 0).map { byDate[today.minusDays(it.toLong())] },
            intensityWeek = weekDays.mapNotNull { it.intensityMinutes }.takeIf { it.isNotEmpty() }?.sum(),
            intensityGoal = health.days.lastOrNull { it.intensityGoal != null }?.intensityGoal,
            features = prefs.healthFeatures,
            sleep = sleep.lastOrNull(),
            weight = weights.lastOrNull(),
            weightChangeKg = if (weights.size >= 2) weights.last().kg - weights[weights.size - 2].kg else null,
            hrv = hrv.lastOrNull(),
            fitnessAge = fitness,
            nutritionCalories = food.lastOrNull()?.takeIf { it.date == today }?.calories,
            week = totalsOf(weekActivities),
            weekStrip = (0 until 7).map { offset -> weekActivities.lastOrNull { it.startedAt.toLocalDate() == monday.plusDays(offset.toLong()) }?.sport },
            recent = shown.take(RECENT_COUNT),
            keyBanner = bannerOf(prefs, status.problem),
            blocks = orderedBlocks(prefs.healthFeatures, prefs.homeOrder).filter { it !in prefs.homeHidden },
            charts = charts,
            refreshing = status.running,
            lastUpdatedMillis = status.lastSuccessMillis,
            problem = status.problem?.takeIf { it != RefreshProblem.KeyRejected && it != RefreshProblem.NoKey },
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), HomeUiState())

    fun onRefresh() {
        viewModelScope.launch { repository.refresh() }
    }

    private fun bannerOf(prefs: UserPreferences, problem: RefreshProblem?): KeyBanner? {
        if (problem == RefreshProblem.KeyRejected) return KeyBanner.Rejected
        val left = prefs.keyExpiresOn?.let { ChronoUnit.DAYS.between(LocalDate.now(), it).toInt() } ?: return null
        return if (left <= EXPIRY_WARNING_DAYS) KeyBanner.Expiring(left) else null
    }

    private fun totalsOf(activities: List<Activity>): WeekTotals = WeekTotals(
        sessions = activities.size,
        seconds = activities.sumOf { it.durationSeconds }.toInt(),
        meters = activities.sumOf { it.distanceMeters ?: 0.0 },
        bySport = activities.groupBy { it.sport }.map { (sport, list) ->
            SportTotal(sport, list.size, list.sumOf { it.durationSeconds }.toInt(), list.sumOf { it.distanceMeters ?: 0.0 })
        }.sortedByDescending { it.seconds },
    )

    private companion object {
        const val RECENT_COUNT = 3
        const val CHART_DAYS = 14
        const val EXPIRY_WARNING_DAYS = 14
        const val STOP_TIMEOUT_MS = 5_000L
    }
}
