package app.pulse.core.data.repository

import app.pulse.core.data.store.GarminCache
import app.pulse.core.data.store.GarminKeyStore
import app.pulse.core.garmin.ApiKeyRejectedException
import app.pulse.core.garmin.GarminApi
import app.pulse.core.garmin.GarminApiException
import app.pulse.core.garmin.activityDetailOf
import app.pulse.core.garmin.activityOf
import app.pulse.core.garmin.daySummaryOf
import app.pulse.core.garmin.fitnessAgeOf
import app.pulse.core.garmin.heartRateZonesOf
import app.pulse.core.garmin.hrvNightsOf
import app.pulse.core.garmin.list
import app.pulse.core.garmin.long
import app.pulse.core.garmin.nutritionDayOf
import app.pulse.core.garmin.profileOf
import app.pulse.core.garmin.sleepNightOf
import app.pulse.core.garmin.text
import app.pulse.core.garmin.weightEntriesFromMetrics
import app.pulse.core.garmin.weightMetricsOf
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
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import java.io.IOException
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
internal class GarminRepositoryImpl @Inject constructor(
    private val api: GarminApi,
    private val cache: GarminCache,
    private val keys: GarminKeyStore,
    private val preferences: UserPreferencesRepository,
) : GarminRepository {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val lock = Mutex()

    private class RawSet(val file: String) {
        val entries = LinkedHashMap<String, JsonObject>()
    }

    private val dayRaw = RawSet("days.json")
    private val activityRaw = RawSet("activities.json")
    private val sleepRaw = RawSet("sleep.json")
    private val hrvRaw = RawSet("hrv.json")
    private val weightRaw = RawSet("weight.json")
    private val foodRaw = RawSet("food.json")
    private val fitnessHistoryRaw = RawSet("fitness-age-history.json")
    private var fitnessAgeRaw: JsonElement? = null
    private var zonesRaw: JsonElement? = null
    private var profileRaw: JsonElement? = null

    private val mutableDays = MutableStateFlow<List<DaySummary>>(emptyList())
    private val mutableActivities = MutableStateFlow<List<Activity>>(emptyList())
    private val mutableSleep = MutableStateFlow<List<SleepNight>>(emptyList())
    private val mutableHrv = MutableStateFlow<List<HrvNight>>(emptyList())
    private val mutableWeight = MutableStateFlow<List<WeightEntry>>(emptyList())
    private val mutableNutrition = MutableStateFlow<List<NutritionDay>>(emptyList())
    private val mutableFitnessAge = MutableStateFlow<FitnessAge?>(null)
    private val mutableFitnessHistory = MutableStateFlow<List<FitnessAge>>(emptyList())
    private val mutableZones = MutableStateFlow<HeartRateZones?>(null)
    private val mutableProfile = MutableStateFlow<GarminProfile?>(null)
    private val mutableStatus = MutableStateFlow(RefreshStatus())

    override val days: StateFlow<List<DaySummary>> = mutableDays.asStateFlow()
    override val activities: StateFlow<List<Activity>> = mutableActivities.asStateFlow()
    override val sleep: StateFlow<List<SleepNight>> = mutableSleep.asStateFlow()
    override val hrv: StateFlow<List<HrvNight>> = mutableHrv.asStateFlow()
    override val weight: StateFlow<List<WeightEntry>> = mutableWeight.asStateFlow()
    override val nutrition: StateFlow<List<NutritionDay>> = mutableNutrition.asStateFlow()
    override val fitnessAge: StateFlow<FitnessAge?> = mutableFitnessAge.asStateFlow()
    override val fitnessAgeHistory: StateFlow<List<FitnessAge>> = mutableFitnessHistory.asStateFlow()
    override val zones: StateFlow<HeartRateZones?> = mutableZones.asStateFlow()
    override val profile: StateFlow<GarminProfile?> = mutableProfile.asStateFlow()
    override val status: StateFlow<RefreshStatus> = mutableStatus.asStateFlow()

    init {
        scope.launch {
            lock.withLock {
                listOf(dayRaw, activityRaw, sleepRaw, hrvRaw, weightRaw, foodRaw, fitnessHistoryRaw).forEach(::loadSet)
                fitnessAgeRaw = cache.read(FITNESS_AGE_FILE)
                zonesRaw = cache.read(ZONES_FILE)
                profileRaw = cache.read(PROFILE_FILE)
                val lastSuccess = (cache.read(META_FILE) as? JsonObject)?.long("lastSuccessMillis")
                publish()
                mutableStatus.value = mutableStatus.value.copy(loaded = true, lastSuccessMillis = lastSuccess)
            }
            // The user's floor for believable heart rates; changing it re-reads the days without a new download.
            preferences.preferences.map { it.minHeartRate }.distinctUntilChanged().collect { floor ->
                lock.withLock {
                    minHeartRate = floor
                    publish()
                }
            }
        }
    }

    private var minHeartRate: Int? = null

    override suspend fun refresh(features: Set<HealthFeature>?) = lock.withLock {
        if (!keys.hasKey()) {
            mutableStatus.value = mutableStatus.value.copy(problem = RefreshProblem.NoKey)
            return@withLock
        }
        mutableStatus.value = mutableStatus.value.copy(running = true, problem = null)
        val enabled = features ?: preferences.preferences.first().healthFeatures
        var problem: RefreshProblem? = null
        try {
            fetchAll(enabled)
            val now = System.currentTimeMillis()
            cache.write(META_FILE, buildJsonObject { put("lastSuccessMillis", now) })
            mutableStatus.value = mutableStatus.value.copy(lastSuccessMillis = now, partial = failedSteps > 0)
        } catch (rejected: ApiKeyRejectedException) {
            problem = RefreshProblem.KeyRejected
        } catch (offline: IOException) {
            problem = RefreshProblem.Network
        } catch (other: GarminApiException) {
            problem = RefreshProblem.Other
        }
        publish()
        mutableStatus.value = mutableStatus.value.copy(running = false, problem = problem)
    }

    private var failedSteps = 0

    private suspend fun fetchAll(enabled: Set<HealthFeature>) {
        failedSteps = 0
        val today = LocalDate.now()
        val firstRun = dayRaw.entries.isEmpty()
        val lastSuccess = mutableStatus.value.lastSuccessMillis?.let { Instant.ofEpochMilli(it).atZone(ZoneId.systemDefault()).toLocalDate() }
        val sinceLast = (lastSuccess ?: today.minusDays(BACKFILL_DAYS)).minusDays(OVERLAP_DAYS)
        val from = if (firstRun) today.minusDays(BACKFILL_DAYS) else maxOf(sinceLast, today.minusDays(BACKFILL_DAYS))

        step {
            api.dailySummaries(from, today).forEach { day -> day.text("calendarDate")?.let { dayRaw.entries[it] = day } }
            if (dayRaw.entries[today.toString()] == null) {
                // Today is missing. Ask for one day further in case the end of the range is exclusive; if Garmin refuses a
                // future date the earlier answer stands.
                try {
                    api.dailySummaries(today, today.plusDays(1)).forEach { day -> day.text("calendarDate")?.let { dayRaw.entries[it] = day } }
                } catch (refused: ApiKeyRejectedException) {
                    throw refused
                } catch (ignored: GarminApiException) {
                }
            }
            save(dayRaw)
        }
        step { fetchActivities(firstRun) }
        step {
            api.heartRateZones()?.let { zonesRaw = it; cache.write(ZONES_FILE, it) }
            api.profileSettings()?.let { profileRaw = it; cache.write(PROFILE_FILE, it) }
        }
        if (HealthFeature.Sleep in enabled) {
            step {
                api.sleepSummaries(from, today).forEach { night -> night.text("calendarDate")?.let { sleepRaw.entries[it] = night } }
                save(sleepRaw)
            }
        }
        if (HealthFeature.Hrv in enabled) {
            step {
                api.hrvSummaries(from, today).forEach { night -> night.text("calendarDate")?.let { hrvRaw.entries[it] = night } }
                save(hrvRaw)
            }
        }
        if (HealthFeature.Weight in enabled) {
            step {
                val weightFrom = if (weightRaw.entries.isEmpty()) today.minusDays(WEIGHT_BACKFILL_DAYS) else today.minusDays(WEIGHT_RECENT_DAYS)
                api.weightRange(weightFrom, today).flatMap { weightMetricsOf(it) }.forEach { metric ->
                    metric.long("timestampGMT")?.let { weightRaw.entries[it.toString()] = metric }
                }
                save(weightRaw)
            }
        }
        if (HealthFeature.Nutrition in enabled) {
            step {
                val daysBack = if (foodRaw.entries.isEmpty()) FOOD_FIRST_DAYS else FOOD_RECENT_DAYS
                for (offset in 0 until daysBack) {
                    val day = today.minusDays(offset.toLong())
                    val log = api.foodLog(day) as? JsonObject ?: continue
                    if (log.list("loggedFoodsWithServingSizes").isNotEmpty()) foodRaw.entries[day.toString()] = log else foodRaw.entries.remove(day.toString())
                }
                save(foodRaw)
            }
        }
        if (HealthFeature.FitnessAge in enabled) {
            step { api.fitnessAge(today)?.let { fitnessAgeRaw = it; cache.write(FITNESS_AGE_FILE, it) } }
            // Earlier readings, fetched once and kept: they are what lets the app say what moved the fitness age.
            step {
                for (offset in FITNESS_HISTORY_OFFSETS) {
                    val day = today.minusDays(offset).toString()
                    if (fitnessHistoryRaw.entries.containsKey(day)) continue
                    val past = try {
                        api.fitnessAge(today.minusDays(offset)) as? JsonObject
                    } catch (rejected: ApiKeyRejectedException) {
                        throw rejected
                    } catch (ignored: GarminApiException) {
                        null
                    }
                    if (past != null && fitnessAgeOf(past) != null) fitnessHistoryRaw.entries[day] = past
                }
                save(fitnessHistoryRaw)
            }
        }
    }

    private suspend fun fetchActivities(firstRun: Boolean) {
        var start = 0
        var pages = 0
        val maxPages = if (firstRun) FIRST_RUN_PAGES else RECENT_PAGES
        while (pages < maxPages) {
            val page = api.activities(start, ACTIVITY_PAGE, null, null)
            if (page.isEmpty()) break
            var added = 0
            page.forEach { entry ->
                val id = entry.long("activityId")?.toString() ?: return@forEach
                if (id !in activityRaw.entries) added++
                activityRaw.entries[id] = entry
            }
            if (page.size < ACTIVITY_PAGE || (!firstRun && added == 0)) break
            start += ACTIVITY_PAGE
            pages++
        }
        save(activityRaw)
    }

    /** One data set's failure, other than a rejected key, should not stop the others. */
    private suspend fun step(block: suspend () -> Unit) {
        try {
            block()
        } catch (rejected: ApiKeyRejectedException) {
            throw rejected
        } catch (failed: GarminApiException) {
            failedSteps++
        }
    }

    override suspend fun activityDetail(id: Long): ActivityDetail? {
        val base = activities.value.firstOrNull { it.id == id } ?: return null
        val file = "activity-$id.json"
        val cached = cache.read(file)
        if (cached != null) return activityDetailOf(base, cached)
        if (!keys.hasKey()) return activityDetailOf(base, null)
        return try {
            val fetched = api.activity(id)
            if (fetched != null) cache.write(file, fetched)
            activityDetailOf(base, fetched)
        } catch (failed: GarminApiException) {
            activityDetailOf(base, null)
        } catch (offline: IOException) {
            activityDetailOf(base, null)
        }
    }

    override fun availability(): FeatureAvailability {
        val withData = HashSet<HealthFeature>()
        if (sleep.value.isNotEmpty()) withData += HealthFeature.Sleep
        if (days.value.any { it.restingHeartRate != null }) withData += HealthFeature.Heart
        if (days.value.any { it.stressAverage != null }) withData += HealthFeature.Stress
        if (days.value.any { it.respirationAverage != null || it.spo2Average != null }) withData += HealthFeature.Breathing
        if (hrv.value.isNotEmpty()) withData += HealthFeature.Hrv
        if (weight.value.isNotEmpty()) withData += HealthFeature.Weight
        if (days.value.any { (it.hydrationMl ?: 0) > 0 }) withData += HealthFeature.Hydration
        if (nutrition.value.any { it.items.isNotEmpty() }) withData += HealthFeature.Nutrition
        if (fitnessAge.value != null) withData += HealthFeature.FitnessAge
        if (days.value.any { it.bodyBatteryHigh != null }) withData += HealthFeature.BodyBattery
        return FeatureAvailability(withData, activities.value.groupingBy { it.sport }.eachCount())
    }

    override suspend fun clear() = lock.withLock {
        cache.clear()
        listOf(dayRaw, activityRaw, sleepRaw, hrvRaw, weightRaw, foodRaw, fitnessHistoryRaw).forEach { it.entries.clear() }
        fitnessAgeRaw = null
        zonesRaw = null
        profileRaw = null
        publish()
        mutableStatus.value = RefreshStatus(loaded = true)
    }

    override suspend fun exportData(out: java.io.OutputStream) = lock.withLock { cache.exportTo(out) }

    override suspend fun importData(input: java.io.InputStream): Boolean = lock.withLock {
        if (!cache.importFrom(input)) return@withLock false
        listOf(dayRaw, activityRaw, sleepRaw, hrvRaw, weightRaw, foodRaw, fitnessHistoryRaw).forEach { it.entries.clear(); loadSet(it) }
        fitnessAgeRaw = cache.read(FITNESS_AGE_FILE)
        zonesRaw = cache.read(ZONES_FILE)
        profileRaw = cache.read(PROFILE_FILE)
        publish()
        true
    }

    private fun loadSet(set: RawSet) {
        (cache.read(set.file) as? JsonObject)?.forEach { (key, value) -> (value as? JsonObject)?.let { set.entries[key] = it } }
    }

    private fun save(set: RawSet) = cache.write(set.file, JsonObject(set.entries))

    private fun publish() {
        mutableDays.value = dayRaw.entries.values.mapNotNull(::daySummaryOf).map { it.withoutHeartRatesBelow(minHeartRate) }.sortedBy { it.date }
        mutableActivities.value = activityRaw.entries.values.mapNotNull(::activityOf).sortedByDescending { it.startedAt }
        mutableSleep.value = sleepRaw.entries.values.mapNotNull { sleepNightOf(it) }.sortedBy { it.date }
        mutableHrv.value = hrvRaw.entries.values.flatMap { hrvNightsOf(it) }.sortedBy { it.date }
        mutableWeight.value = weightEntriesFromMetrics(weightRaw.entries.values.toList())
        mutableNutrition.value = foodRaw.entries.map { (day, log) -> nutritionDayOf(LocalDate.parse(day), log) }.sortedBy { it.date }
        mutableFitnessAge.value = fitnessAgeOf(fitnessAgeRaw)
        mutableFitnessHistory.value = (fitnessHistoryRaw.entries.values + listOfNotNull(fitnessAgeRaw as? JsonObject))
            .mapNotNull { fitnessAgeOf(it) }
            .filter { it.date != null }
            .distinctBy { it.date }
            .sortedBy { it.date }
        mutableZones.value = heartRateZonesOf(zonesRaw)
        mutableProfile.value = profileOf(profileRaw)
    }

    private companion object {
        const val BACKFILL_DAYS = 120L
        val FITNESS_HISTORY_OFFSETS = listOf(7L, 14L, 21L, 28L, 42L, 56L, 84L)
        const val OVERLAP_DAYS = 3L
        const val WEIGHT_BACKFILL_DAYS = 365L
        const val WEIGHT_RECENT_DAYS = 14L
        const val FOOD_FIRST_DAYS = 14
        const val FOOD_RECENT_DAYS = 3
        const val ACTIVITY_PAGE = 20
        const val FIRST_RUN_PAGES = 15
        const val RECENT_PAGES = 3
        const val META_FILE = "meta.json"
        const val FITNESS_AGE_FILE = "fitness-age.json"
        const val ZONES_FILE = "zones.json"
        const val PROFILE_FILE = "profile.json"
    }
}

/** The day with any resting, lowest or highest heart rate under [floor] dropped, as a false reading is not data. */
private fun DaySummary.withoutHeartRatesBelow(floor: Int?): DaySummary {
    if (floor == null) return this
    fun keep(bpm: Int?) = bpm?.takeIf { it >= floor }
    return copy(restingHeartRate = keep(restingHeartRate), minHeartRate = keep(minHeartRate), maxHeartRate = keep(maxHeartRate))
}
