package app.pulse.core.garmin

import app.pulse.core.model.DaySummary
import kotlinx.serialization.json.JsonObject
import java.time.LocalDate

/** Reads one entry of `/usersummary-service/v2/dailysummaries`. */
fun daySummaryOf(day: JsonObject): DaySummary? {
    val date = day.text("calendarDate")?.let { runCatching { LocalDate.parse(it) }.getOrNull() } ?: return null
    val movement = day.sub("movement")
    val steps = movement?.sub("steps")
    val floors = movement?.sub("floorsAscended")
    val calories = day.sub("calories")
    val heart = day.sub("heartRate")
    val intensity = day.sub("intensityMinutes")
    val stress = day.sub("stress")
    val breathing = day.sub("respiration")
    val oxygen = day.sub("pulseOx")
    val water = day.sub("hydration")
    val battery = day.sub("bodyBattery")
    val chronology = day.sub("wellnessChronology")
    return DaySummary(
        date = date,
        steps = steps?.whole("value"),
        stepGoal = steps?.whole("goal"),
        distanceMeters = steps?.number("distanceInMeters"),
        floorsUp = floors?.whole("value"),
        floorsGoal = floors?.whole("goal"),
        caloriesTotal = calories?.whole("burnedTotal"),
        caloriesActive = calories?.whole("burnedActive"),
        caloriesResting = calories?.whole("burnedResting"),
        restingHeartRate = heart?.reading("restingValue"),
        minHeartRate = heart?.reading("minValue"),
        maxHeartRate = heart?.reading("maxValue"),
        moderateMinutes = intensity?.whole("moderate"),
        vigorousMinutes = intensity?.whole("vigorous"),
        intensityGoal = intensity?.whole("goal"),
        stressAverage = stress?.reading("avgLevel"),
        stressMax = stress?.reading("maxLevel"),
        stressQualifier = stress?.text("qualifier"),
        stressRestShare = stress?.number("restProportion"),
        stressLowShare = stress?.number("lowStressProportion"),
        stressMediumShare = stress?.number("mediumStressProportion"),
        stressHighShare = stress?.number("highStressProportion"),
        stressRestMs = stress?.long("restDurationInMillis"),
        stressLowMs = stress?.long("lowStressDurationInMillis"),
        stressMediumMs = stress?.long("mediumStressDurationInMillis"),
        stressHighMs = stress?.long("highStressDurationInMillis"),
        respirationAverage = breathing?.reading("avgValue"),
        respirationMin = breathing?.reading("minValue"),
        respirationMax = breathing?.reading("maxValue"),
        spo2Average = oxygen?.reading("avgValue"),
        spo2Min = oxygen?.reading("minValue"),
        hydrationMl = water?.whole("consumedInMl"),
        hydrationGoalMl = water?.whole("goalInMl"),
        floorsDown = movement?.sub("floorsDescended")?.whole("value"),
        bodyBatteryHigh = battery?.reading("maxValue"),
        bodyBatteryLow = battery?.reading("minValue"),
        bodyBatteryLatest = battery?.reading("latestValue"),
        bodyBatteryCharged = battery?.reading("chargedValue"),
        bodyBatteryDrained = battery?.reading("drainedValue"),
        wornSeconds = chronology?.long("totalDurationInMillis")?.let { (it / 1000).toInt() },
    )
}

/**
 * A sensor reading. Garmin writes -1 (no reading) or -2 (too much movement) where the watch measured nothing, for
 * example on a day it was not worn, so a negative value means no data, not a value.
 */
private fun JsonObject.reading(key: String): Int? = whole(key)?.takeIf { it >= 0 }
