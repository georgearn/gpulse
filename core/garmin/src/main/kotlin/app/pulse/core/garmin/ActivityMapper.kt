package app.pulse.core.garmin

import app.pulse.core.model.Activity
import app.pulse.core.model.ActivityDetail
import app.pulse.core.model.ActivitySplit
import app.pulse.core.model.ActivitySplitBest
import app.pulse.core.model.SportGroup
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import java.time.LocalDateTime

/** Which of the app's workout groups one of Garmin's activity type keys belongs to. */
fun sportGroupOf(typeKey: String): SportGroup {
    val key = typeKey.lowercase()
    return when {
        "swim" in key -> SportGroup.Swimming
        "run" in key || key == "track_running" -> SportGroup.Running
        "cycl" in key || "bik" in key || "ride" in key || key == "bmx" -> SportGroup.Cycling
        "walk" in key || "hik" in key || "mountaineering" in key -> SportGroup.Walking
        "strength" in key || "weight" in key || "lifting" in key -> SportGroup.Strength
        "cardio" in key || "elliptical" in key || "stair" in key || "row" in key || "hiit" in key || "fitness" in key -> SportGroup.Cardio
        else -> SportGroup.Other
    }
}

private fun localTime(text: String?): LocalDateTime? =
    text?.let { runCatching { LocalDateTime.parse(it.replace(' ', 'T').substringBefore('.')) }.getOrNull() }

private val SPLIT_DISTANCES = listOf(1000, 1609, 5000)

/** One entry of `/activitylist-service/activities/search/activities`. Activities without an id or a start time are skipped. */
fun activityOf(entry: JsonObject): Activity? {
    val id = entry.long("activityId") ?: return null
    val started = localTime(entry.text("startTimeLocal")) ?: return null
    val typeKey = entry.sub("activityType")?.text("typeKey") ?: entry.sub("activityTypeDTO")?.text("typeKey") ?: "other"
    return Activity(
        id = id,
        name = entry.text("activityName").orEmpty(),
        typeKey = typeKey,
        sport = sportGroupOf(typeKey),
        startedAt = started,
        durationSeconds = entry.number("duration") ?: 0.0,
        movingSeconds = entry.number("movingDuration"),
        distanceMeters = entry.number("distance")?.takeIf { it > 0 },
        averageSpeed = entry.number("averageSpeed")?.takeIf { it > 0 },
        maxSpeed = entry.number("maxSpeed")?.takeIf { it > 0 },
        averageHeartRate = entry.whole("averageHR"),
        maxHeartRate = entry.whole("maxHR"),
        calories = entry.whole("calories"),
        steps = entry.whole("steps"),
        elevationGain = entry.number("elevationGain"),
        elevationLoss = entry.number("elevationLoss"),
        averageCadence = entry.number("averageRunningCadenceInStepsPerMinute"),
        maxCadence = entry.number("maxRunningCadenceInStepsPerMinute"),
        averagePower = entry.number("avgPower"),
        maxPower = entry.number("maxPower"),
        normalizedPower = entry.number("normPower"),
        strideLengthCm = entry.number("avgStrideLength"),
        groundContactMs = entry.number("avgGroundContactTime"),
        verticalOscillationCm = entry.number("avgVerticalOscillation"),
        verticalRatio = entry.number("avgVerticalRatio"),
        aerobicEffect = entry.number("aerobicTrainingEffect"),
        anaerobicEffect = entry.number("anaerobicTrainingEffect"),
        trainingEffectLabel = entry.text("trainingEffectLabel"),
        trainingLoad = entry.number("activityTrainingLoad"),
        bodyBatteryChange = entry.whole("differenceBodyBattery"),
        lapCount = entry.whole("lapCount"),
        locationName = entry.text("locationName"),
        isPersonalRecord = entry.flag("pr") || entry.flag("isPR"),
        isManual = entry.flag("manualActivity"),
        heartRateZoneSeconds = (1..ZONES).map { entry.number("hrTimeInZone_$it") ?: 0.0 }.takeIf { zones -> zones.any { it > 0 } }.orEmpty(),
        bestSplits = SPLIT_DISTANCES.mapNotNull { distance -> entry.number("fastestSplit_$distance")?.let { ActivitySplitBest(distance, it) } },
        strokes = entry.whole("strokes"),
    )
}

private const val ZONES = 5

/** The extra figures of `/activity-service/activity/{id}`, added to the summary the list already gave. */
fun activityDetailOf(base: Activity, element: JsonElement?): ActivityDetail {
    val root = element.asObject()
    val summary = root?.sub("summaryDTO")
    val splits = root?.list("splitSummaries").orEmpty().mapNotNull { it.asObject()?.let(::splitOf) }
    return ActivityDetail(base, summary?.whole("minHR"), splits, null)
}

private fun splitOf(entry: JsonObject): ActivitySplit? {
    val type = entry.text("splitType") ?: return null
    return ActivitySplit(
        type = type,
        distanceMeters = entry.number("distance") ?: 0.0,
        durationSeconds = entry.number("duration") ?: 0.0,
        averageSpeed = entry.number("averageSpeed")?.takeIf { it > 0 },
        averageHeartRate = entry.whole("averageHR"),
        maxHeartRate = entry.whole("maxHR"),
        averageCadence = entry.number("averageRunCadence"),
        averagePower = entry.number("averagePower")?.takeIf { it > 0 },
        splitCount = entry.whole("noOfSplits") ?: 1,
    )
}
