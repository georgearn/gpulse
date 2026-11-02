package app.pulse.feature.training

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.pulse.core.data.repository.GarminRepository
import app.pulse.core.data.repository.UserPreferencesRepository
import app.pulse.core.model.Activity
import app.pulse.core.model.DaySummary
import app.pulse.core.model.SportGroup
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.TemporalAdjusters
import javax.inject.Inject

internal data class WeekBar(val weekStart: LocalDate, val seconds: Int)

internal data class TrainingUiState(
    val loaded: Boolean = false,
    /** The sports switched on in setup; the filter offers these. */
    val sports: List<SportGroup> = emptyList(),
    val filter: SportGroup? = null,
    val workouts: List<Activity> = emptyList(),
    val weeks: List<WeekBar> = emptyList(),
    val records: List<RecordEntry> = emptyList(),
)

@HiltViewModel
internal class TrainingViewModel @Inject constructor(
    repository: GarminRepository,
    preferences: UserPreferencesRepository,
) : ViewModel() {
    private val filter = MutableStateFlow<SportGroup?>(null)

    val state: StateFlow<TrainingUiState> = combine(
        repository.activities, repository.days, preferences.preferences, filter, repository.status,
    ) { activities, days, prefs, filter, status ->
        val enabled = SportGroup.entries.filter { it in prefs.sportGroups }
        val shown = activities.filter { it.sport in prefs.sportGroups }
        val selected = filter?.takeIf { it in enabled }
        val workouts = if (selected == null) shown else shown.filter { it.sport == selected }
        TrainingUiState(
            loaded = status.loaded,
            sports = enabled,
            filter = selected,
            workouts = workouts,
            weeks = weeksOf(workouts),
            records = recordsOf(workouts, days),
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), TrainingUiState())

    fun onFilter(sport: SportGroup?) = filter.update { sport }

    private fun weeksOf(workouts: List<Activity>): List<WeekBar> {
        val thisMonday = LocalDate.now().with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
        return (WEEKS - 1 downTo 0).map { back ->
            val start = thisMonday.minusWeeks(back.toLong())
            val end = start.plusDays(DAYS_IN_WEEK)
            WeekBar(start, workouts.filter { val day = it.startedAt.toLocalDate(); !day.isBefore(start) && day.isBefore(end) }.sumOf { it.durationSeconds }.toInt())
        }
    }

    private fun recordsOf(workouts: List<Activity>, days: List<DaySummary>): List<RecordEntry> {
        val records = ArrayList<RecordEntry>()
        fun best(distance: Int) = workouts.filter { it.sport == SportGroup.Running }
            .mapNotNull { activity -> activity.bestSplits.firstOrNull { it.distanceMeters == distance }?.let { activity to it.seconds } }
            .minByOrNull { it.second }
        best(SPLIT_1K)?.let { (a, s) -> records += RecordEntry(RecordKind.Fastest1k, a, s) }
        best(SPLIT_MILE)?.let { (a, s) -> records += RecordEntry(RecordKind.FastestMile, a, s) }
        best(SPLIT_5K)?.let { (a, s) -> records += RecordEntry(RecordKind.Fastest5k, a, s) }
        workouts.filter { it.distanceMeters != null }.maxByOrNull { it.distanceMeters ?: 0.0 }?.let { records += RecordEntry(RecordKind.LongestDistance, it, it.distanceMeters ?: 0.0) }
        workouts.maxByOrNull { it.durationSeconds }?.let { records += RecordEntry(RecordKind.LongestTime, it, it.durationSeconds) }
        workouts.filter { it.trainingLoad != null }.maxByOrNull { it.trainingLoad ?: 0.0 }?.let { records += RecordEntry(RecordKind.HighestLoad, it, it.trainingLoad ?: 0.0) }
        workouts.filter { it.calories != null }.maxByOrNull { it.calories ?: 0 }?.let { records += RecordEntry(RecordKind.MostCalories, it, (it.calories ?: 0).toDouble()) }
        days.filter { it.steps != null }.maxByOrNull { it.steps ?: 0 }?.let { records += RecordEntry(RecordKind.BestStepsDay, null, (it.steps ?: 0).toDouble(), it.date) }
        return records
    }

    private companion object {
        const val WEEKS = 8
        const val DAYS_IN_WEEK = 7L
        const val SPLIT_1K = 1000
        const val SPLIT_MILE = 1609
        const val SPLIT_5K = 5000
        const val STOP_TIMEOUT_MS = 5_000L
    }
}

internal enum class RecordKind { Fastest1k, FastestMile, Fastest5k, LongestDistance, LongestTime, HighestLoad, MostCalories, BestStepsDay }

/** One personal best: [value] is seconds for the fastest efforts and the longest workout, metres for distance, and so on. */
internal data class RecordEntry(val kind: RecordKind, val activity: Activity?, val value: Double, val date: LocalDate? = null)
