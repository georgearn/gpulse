package app.pulse.core.garmin

import app.pulse.core.model.FitnessAge
import app.pulse.core.model.FitnessAgeFactor
import app.pulse.core.model.GarminProfile
import app.pulse.core.model.HeartRateZones
import app.pulse.core.model.HrvNight
import app.pulse.core.model.MealItem
import app.pulse.core.model.MeasurementSystem
import app.pulse.core.model.NutritionDay
import app.pulse.core.model.SleepNight
import app.pulse.core.model.WeightEntry
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import java.time.LocalDate

private fun date(text: String?): LocalDate? = text?.let { runCatching { LocalDate.parse(it.take(DATE_LENGTH)) }.getOrNull() }

private const val DATE_LENGTH = 10
private const val GRAMS_PER_KG = 1000.0

/** One night of `dailySleep` or an entry of `dailySleepSummariesByDate`; null when the night has no recorded sleep. */
fun sleepNightOf(element: JsonElement?): SleepNight? {
    val root = element.asObject() ?: return null
    val night = root.sub("dailySleepDTO") ?: root
    val total = night.whole("sleepTimeSeconds")?.takeIf { it > 0 } ?: return null
    val day = date(night.text("calendarDate")) ?: return null
    return SleepNight(
        date = day,
        startMillis = night.long("sleepStartTimestampGMT") ?: 0L,
        endMillis = night.long("sleepEndTimestampGMT") ?: 0L,
        totalSeconds = total,
        deepSeconds = night.whole("deepSleepSeconds"),
        lightSeconds = night.whole("lightSleepSeconds"),
        remSeconds = night.whole("remSleepSeconds"),
        awakeSeconds = night.whole("awakeSleepSeconds"),
        awakeCount = night.whole("awakeCount"),
        averageHeartRate = night.whole("avgHeartRate"),
        averageSpo2 = night.whole("averageSpO2Value"),
        averageRespiration = night.whole("averageRespirationValue"),
        averageStress = night.number("avgSleepStress")?.toInt(),
        sleepNeedMinutes = night.sub("sleepNeed")?.whole("actual"),
    )
}

/** Entries of the HRV endpoints: a bare summary, one wrapped in `hrvSummary`, or a list under `hrvSummaries`. */
fun hrvNightsOf(element: JsonElement?): List<HrvNight> {
    val root = element.asObject()
    val entries: List<JsonObject> = when {
        element is kotlinx.serialization.json.JsonArray -> element.mapNotNull { it.asObject() }
        root == null -> emptyList()
        root.list("hrvSummaries").isNotEmpty() -> root.list("hrvSummaries").mapNotNull { it.asObject() }
        root.sub("hrvSummary") != null -> listOfNotNull(root.sub("hrvSummary"))
        else -> listOf(root)
    }
    return entries.mapNotNull { entry ->
        val day = date(entry.text("calendarDate")) ?: return@mapNotNull null
        val baseline = entry.sub("baseline")
        HrvNight(
            date = day,
            lastNightAverage = entry.whole("lastNightAvg"),
            weeklyAverage = entry.whole("weeklyAvg"),
            lastNightHigh = entry.whole("lastNight5MinHigh"),
            baselineLow = baseline?.whole("balancedLow"),
            baselineHigh = baseline?.whole("balancedUpper"),
            status = entry.text("status"),
        )
    }.filter { it.lastNightAverage != null || it.weeklyAverage != null }
}

/** The individual measurements inside a `/weight-service/weight/range` response. */
fun weightMetricsOf(element: JsonElement?): List<JsonObject> =
    element.asObject()?.list("dailyWeightSummaries").orEmpty().flatMap { summary ->
        summary.asObject()?.list("allWeightMetrics").orEmpty()
    }.mapNotNull { it.asObject() }

/** Weight measurements, newest last. Weights arrive in grams. */
fun weightEntriesFromMetrics(metrics: List<JsonObject>): List<WeightEntry> = metrics.mapNotNull { entry ->
    val grams = entry.number("weight")?.takeIf { it > 0 } ?: return@mapNotNull null
    val day = date(entry.text("calendarDate")) ?: return@mapNotNull null
    WeightEntry(
        date = day,
        timestampMillis = entry.long("timestampGMT") ?: entry.long("date") ?: 0L,
        kg = grams / GRAMS_PER_KG,
        bmi = entry.number("bmi"),
        bodyFatPercent = entry.number("bodyFat"),
        bodyWaterPercent = entry.number("bodyWater"),
        muscleKg = entry.number("muscleMass")?.div(GRAMS_PER_KG),
        boneKg = entry.number("boneMass")?.div(GRAMS_PER_KG),
    )
}.distinctBy { it.timestampMillis }.sortedBy { it.timestampMillis }

fun weightEntriesOf(element: JsonElement?): List<WeightEntry> = weightEntriesFromMetrics(weightMetricsOf(element))

/**
 * The foods of `/nutrition-service/food/logs/{date}`. Field names follow Garmin's food log response; the account the
 * other responses were checked against had no entries, so these were not seen with data.
 */
fun nutritionDayOf(day: LocalDate, element: JsonElement?): NutritionDay {
    val root = element.asObject()
    val items = root?.list("loggedFoodsWithServingSizes").orEmpty().mapNotNull { food ->
        val entry = food.asObject() ?: return@mapNotNull null
        val nutrition = entry.sub("nutritionContents") ?: entry
        val name = entry.sub("foodMetaData")?.text("foodName") ?: entry.text("foodName") ?: entry.text("name") ?: return@mapNotNull null
        MealItem(
            name = name,
            meal = entry.text("mealName") ?: entry.text("mealTypeName"),
            calories = nutrition.whole("calories"),
            proteinG = nutrition.number("protein"),
            carbsG = nutrition.number("carbs") ?: nutrition.number("carbohydrates"),
            fatG = nutrition.number("fat"),
        )
    }
    return NutritionDay(day, items)
}

fun fitnessAgeOf(element: JsonElement?): FitnessAge? {
    val root = element.asObject() ?: return null
    val age = root.number("fitnessAge") ?: return null
    val factors = root.sub("components")?.entries.orEmpty().mapNotNull { (key, value) ->
        val factor = value.asObject() ?: return@mapNotNull null
        FitnessAgeFactor(key, factor.number("value"), factor.number("targetValue"), factor.number("potentialAge"), factor.whole("priority"), factor.flag("stale"))
    }
    return FitnessAge(
        date = date(root.text("lastUpdated")),
        fitnessAge = age,
        chronologicalAge = root.whole("chronologicalAge"),
        achievableAge = root.number("achievableFitnessAge"),
        previousAge = root.number("previousFitnessAge"),
        factors = factors,
    )
}

fun heartRateZonesOf(element: JsonElement?): HeartRateZones? {
    val rows = (element as? kotlinx.serialization.json.JsonArray)?.mapNotNull { it.asObject() } ?: return null
    val row = rows.firstOrNull { it.text("sport") == "DEFAULT" } ?: rows.firstOrNull() ?: return null
    val floors = (1..ZONE_COUNT).mapNotNull { row.whole("zone${it}Floor") }
    if (floors.size != ZONE_COUNT) return null
    return HeartRateZones(floors, row.whole("maxHeartRateUsed"), row.whole("restingHeartRateUsed"), row.whole("lactateThresholdHeartRateUsed"))
}

private const val ZONE_COUNT = 5

fun profileOf(element: JsonElement?): GarminProfile? {
    val root = element.asObject() ?: return null
    val system = when (root.text("measurementSystem")) {
        null, "metric" -> MeasurementSystem.Metric
        else -> MeasurementSystem.Imperial
    }
    return GarminProfile(system, root.text("timeZone"), root.sub("firstDayOfWeek")?.text("dayName"))
}
