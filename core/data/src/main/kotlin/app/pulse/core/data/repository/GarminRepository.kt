package app.pulse.core.data.repository

import app.pulse.core.model.Activity
import app.pulse.core.model.ActivityDetail
import app.pulse.core.model.DaySummary
import app.pulse.core.model.FitnessAge
import app.pulse.core.model.GarminProfile
import app.pulse.core.model.HealthFeature
import app.pulse.core.model.HeartRateZones
import app.pulse.core.model.HrvNight
import app.pulse.core.model.NutritionDay
import app.pulse.core.model.SleepNight
import app.pulse.core.model.SportGroup
import app.pulse.core.model.WeightEntry
import kotlinx.coroutines.flow.StateFlow

enum class RefreshProblem {
    /** No key is stored. */
    NoKey,

    /** Garmin refused the key: it expired, was deleted or was mistyped. */
    KeyRejected,
    Network,
    Other,
}

data class RefreshStatus(
    val running: Boolean = false,
    /** False until the stored data has been read from disk, so a screen can tell "loading" from "nothing yet". */
    val loaded: Boolean = false,
    val lastSuccessMillis: Long? = null,
    val problem: RefreshProblem? = null,
    /** True when the last refresh got most of the data but one data set failed. */
    val partial: Boolean = false,
)

/** What the account's data holds, as found after a refresh; used to offer only the features that have something to show. */
data class FeatureAvailability(
    val healthWithData: Set<HealthFeature>,
    val workoutCounts: Map<SportGroup, Int>,
)

/** Everything the app shows comes from here: Garmin's Personal API, kept on the phone between refreshes. */
interface GarminRepository {
    /** Days with their totals, oldest first. */
    val days: StateFlow<List<DaySummary>>

    /** Activities, newest first. */
    val activities: StateFlow<List<Activity>>
    val sleep: StateFlow<List<SleepNight>>
    val hrv: StateFlow<List<HrvNight>>
    val weight: StateFlow<List<WeightEntry>>
    val nutrition: StateFlow<List<NutritionDay>>
    val fitnessAge: StateFlow<FitnessAge?>

    /** Fitness age as Garmin reported it on earlier days, oldest first, the latest included; one entry per distinct update. */
    val fitnessAgeHistory: StateFlow<List<FitnessAge>>
    val zones: StateFlow<HeartRateZones?>
    val profile: StateFlow<GarminProfile?>
    val status: StateFlow<RefreshStatus>

    /**
     * Fetches what changed since the last refresh. Only the health features switched on are fetched, unless
     * [features] says otherwise (setup fetches all of them to see which have data).
     */
    suspend fun refresh(features: Set<HealthFeature>? = null)

    suspend fun activityDetail(id: Long): ActivityDetail?

    /** Which features have data in what is stored now. */
    fun availability(): FeatureAvailability

    /** Forgets everything stored from Garmin, for when the account or key changes. */
    suspend fun clear()

    /** Writes everything fetched so far into a zip. The file holds health data unencrypted. */
    suspend fun exportData(out: java.io.OutputStream)

    /** Replaces what is stored with a zip written by [exportData]; false when the file is not one. */
    suspend fun importData(input: java.io.InputStream): Boolean
}
