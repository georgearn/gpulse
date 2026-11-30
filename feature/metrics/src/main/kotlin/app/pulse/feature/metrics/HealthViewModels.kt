package app.pulse.feature.metrics

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.pulse.core.data.repository.GarminRepository
import app.pulse.core.data.repository.UserPreferencesRepository
import app.pulse.core.model.Activity
import app.pulse.core.model.DaySummary
import app.pulse.core.model.HeartRateZones
import app.pulse.core.model.FitnessAge
import app.pulse.core.model.HealthTopic
import app.pulse.core.model.HrvNight
import app.pulse.core.model.NutritionDay
import app.pulse.core.model.SleepNight
import app.pulse.core.model.WeightEntry
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import java.time.LocalDate
import javax.inject.Inject

internal enum class HealthRange(val days: Int) { Week(7), Month(30), Quarter(90) }

internal data class OverviewUiState(
    val loaded: Boolean = false,
    val topics: List<HealthTopic> = listOf(HealthTopic.Activity),
    val days: List<DaySummary> = emptyList(),
    val sleep: List<SleepNight> = emptyList(),
    val hrv: List<HrvNight> = emptyList(),
    val weight: List<WeightEntry> = emptyList(),
    val nutrition: List<NutritionDay> = emptyList(),
    val fitnessAge: FitnessAge? = null,
)

@HiltViewModel
internal class HealthOverviewViewModel @Inject constructor(
    repository: GarminRepository,
    preferences: UserPreferencesRepository,
) : ViewModel() {
    val state: StateFlow<OverviewUiState> = combine(
        repository.days, repository.sleep, repository.hrv, repository.weight,
        combine(repository.nutrition, repository.fitnessAge, preferences.preferences, repository.status) { food, fitness, prefs, status ->
            arrayOf(food, fitness, prefs, status)
        },
    ) { days, sleep, hrv, weight, rest ->
        @Suppress("UNCHECKED_CAST")
        val food = rest[0] as List<NutritionDay>
        val fitness = rest[1] as FitnessAge?
        val prefs = rest[2] as app.pulse.core.model.UserPreferences
        val status = rest[3] as app.pulse.core.data.repository.RefreshStatus
        OverviewUiState(
            loaded = status.loaded,
            topics = listOf(HealthTopic.Activity) + HealthTopic.entries.filter { it.feature != null && it.feature in prefs.healthFeatures },
            days = days, sleep = sleep, hrv = hrv, weight = weight, nutrition = food, fitnessAge = fitness,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), OverviewUiState())

    private companion object {
        const val STOP_TIMEOUT_MS = 5_000L
    }
}

internal data class DetailUiState(
    val topic: HealthTopic = HealthTopic.Activity,
    val range: HealthRange = HealthRange.Week,
    /** The days of the range, oldest first, ending today; a day without totals is null. */
    val dates: List<LocalDate> = emptyList(),
    val days: List<DaySummary?> = emptyList(),
    val sleep: List<SleepNight> = emptyList(),
    val hrv: List<HrvNight> = emptyList(),
    val weight: List<WeightEntry> = emptyList(),
    val nutrition: List<NutritionDay> = emptyList(),
    val fitnessAge: FitnessAge? = null,
    val zones: HeartRateZones? = null,
    val fitnessHistory: List<FitnessAge> = emptyList(),
    /** The latest weigh-in whatever its date, for what a BMI means in kilograms. */
    val latestWeightKg: Double? = null,
    /** The workouts inside the range, newest first. */
    val activities: List<Activity> = emptyList(),
    val selected: LocalDate = LocalDate.now(),
)

@HiltViewModel
internal class HealthDetailViewModel @Inject constructor(
    savedState: SavedStateHandle,
    repository: GarminRepository,
) : ViewModel() {
    private val topic = HealthTopic.entries.firstOrNull { it.name == savedState.get<String>("topic") } ?: HealthTopic.Activity
    private val range = MutableStateFlow(HealthRange.Week)
    private val selected = MutableStateFlow(LocalDate.now())

    private class Data(
        val days: List<DaySummary>,
        val sleep: List<SleepNight>,
        val hrv: List<HrvNight>,
        val weight: List<WeightEntry>,
        val nutrition: List<NutritionDay>,
        val fitnessAge: FitnessAge?,
        val zones: HeartRateZones?,
        val activities: List<Activity>,
        val fitnessHistory: List<FitnessAge>,
    )

    private val data = combine(
        repository.days, repository.sleep, repository.hrv,
        combine(repository.weight, repository.nutrition, repository.fitnessAge) { weight, food, fitness -> Triple(weight, food, fitness) },
        combine(repository.zones, repository.activities, repository.fitnessAgeHistory) { zones, activities, history -> Triple(zones, activities, history) },
    ) { days, sleep, hrv, rest, heart -> Data(days, sleep, hrv, rest.first, rest.second, rest.third, heart.first, heart.second, heart.third) }

    val state: StateFlow<DetailUiState> = combine(range, selected, data) { range, selected, data ->
        val today = LocalDate.now()
        val dates = (range.days - 1 downTo 0).map { today.minusDays(it.toLong()) }
        val first = dates.first()
        val byDate = data.days.associateBy { it.date }
        DetailUiState(
            topic = topic, range = range, dates = dates, days = dates.map { byDate[it] },
            sleep = data.sleep.filter { !it.date.isBefore(first) }, hrv = data.hrv.filter { !it.date.isBefore(first) },
            weight = data.weight.filter { !it.date.isBefore(first) }, nutrition = data.nutrition.filter { !it.date.isBefore(first) },
            fitnessAge = data.fitnessAge, zones = data.zones, fitnessHistory = data.fitnessHistory, latestWeightKg = data.weight.lastOrNull()?.kg,
            activities = data.activities.filter { !it.startedAt.toLocalDate().isBefore(first) },
            selected = selected,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), DetailUiState(topic = topic))

    fun onRange(next: HealthRange) = range.update { next }

    fun onSelect(date: LocalDate) = selected.update { date }

    private companion object {
        const val STOP_TIMEOUT_MS = 5_000L
    }
}
