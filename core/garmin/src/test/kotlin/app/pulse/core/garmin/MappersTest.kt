package app.pulse.core.garmin

import app.pulse.core.model.SportGroup
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test
import java.io.File
import java.time.LocalDate

class MappersTest {
    private fun obj(text: String) = Json.parseToJsonElement(text) as JsonObject

    @Test
    fun daySummaryReadsNestedFigures() {
        val day = daySummaryOf(
            obj(
                """{"calendarDate":"2026-10-20","movement":{"steps":{"value":9436,"goal":6310,"distanceInMeters":7906.0},
                "floorsAscended":{"value":12,"goal":10}},"calories":{"burnedTotal":2862,"burnedActive":551,"burnedResting":2311},
                "heartRate":{"restingValue":72,"minValue":63,"maxValue":123},"intensityMinutes":{"goal":150,"moderate":2,"vigorous":1},
                "stress":{"avgLevel":31,"qualifier":"calm_awake","restProportion":0.23,"restDurationInMillis":19920000,"highStressDurationInMillis":660000},"hydration":{},"pulseOx":{"avgAltitudeInMeters":77.0}}""",
            ),
        )!!
        assertEquals(LocalDate.of(2026, 10, 20), day.date)
        assertEquals(9436, day.steps)
        assertEquals(6310, day.stepGoal)
        assertEquals(12, day.floorsUp)
        assertEquals(72, day.restingHeartRate)
        assertEquals(4, day.intensityMinutes)
        assertEquals("calm_awake", day.stressQualifier)
        assertEquals(19_920_000L, day.stressRestMs)
        assertEquals(660_000L, day.stressHighMs)
        assertNull(day.stressLowMs)
        assertNull(day.hydrationMl)
        assertNull(day.spo2Average)
    }

    @Test
    fun daySummaryWithoutStepsKeepsThemNull() {
        val day = daySummaryOf(obj("""{"calendarDate":"2026-10-29","movement":{"steps":{"goal":12850}}}"""))!!
        assertNull(day.steps)
        assertEquals(12850, day.stepGoal)
    }

    @Test
    fun sleepWithoutRecordedSleepIsSkipped() {
        assertNull(sleepNightOf(obj("""{"calendarDate":null,"sleepTimeSeconds":null}""")))
    }

    @Test
    fun sleepReadsFlatAndWrappedShapes() {
        val flat = """{"calendarDate":"2026-10-30","sleepTimeSeconds":27000,"deepSleepSeconds":5000,"remSleepSeconds":6000,"sleepNeed":{"actual":480}}"""
        assertEquals(27000, sleepNightOf(obj(flat))!!.totalSeconds)
        assertEquals(480, sleepNightOf(obj(flat))!!.sleepNeedMinutes)
        assertEquals(27000, sleepNightOf(obj("""{"dailySleepDTO":$flat}"""))!!.totalSeconds)
    }

    @Test
    fun weightComesInGrams() {
        val entries = weightEntriesOf(
            obj(
                """{"dailyWeightSummaries":[{"allWeightMetrics":[{"calendarDate":"2026-10-31","timestampGMT":2,"weight":91400.0,"bmi":null},
                {"calendarDate":"2026-10-30","timestampGMT":1,"weight":91300.0}]}]}""",
            ),
        )
        assertEquals(listOf(91.3, 91.4), entries.map { it.kg })
    }

    @Test
    fun activityReadsRunningFigures() {
        val run = activityOf(
            obj(
                """{"activityId":42,"activityName":"Run","activityType":{"typeKey":"treadmill_running"},"startTimeLocal":"2026-10-28 18:39:56",
                "duration":663.3,"distance":2020.0,"averageSpeed":3.045,"averageHR":171.0,"hrTimeInZone_1":12.0,"hrTimeInZone_4":273.0,
                "fastestSplit_1000":289.5,"steps":1836,"pr":false}""",
            ),
        )!!
        assertEquals(SportGroup.Running, run.sport)
        assertEquals(18, run.startedAt.hour)
        assertEquals(171, run.averageHeartRate)
        assertEquals(328, run.averagePaceSecondsPerKm)
        assertEquals(listOf(12.0, 0.0, 0.0, 273.0, 0.0), run.heartRateZoneSeconds)
        assertEquals(1000, run.bestSplits.single().distanceMeters)
    }

    @Test
    fun sportGroupsFollowTheTypeKey() {
        assertEquals(SportGroup.Running, sportGroupOf("trail_running"))
        assertEquals(SportGroup.Cycling, sportGroupOf("road_biking"))
        assertEquals(SportGroup.Cycling, sportGroupOf("indoor_cycling"))
        assertEquals(SportGroup.Walking, sportGroupOf("hiking"))
        assertEquals(SportGroup.Swimming, sportGroupOf("lap_swimming"))
        assertEquals(SportGroup.Strength, sportGroupOf("strength_training"))
        assertEquals(SportGroup.Cardio, sportGroupOf("indoor_rowing"))
        assertEquals(SportGroup.Other, sportGroupOf("yoga"))
    }

    @Test
    fun heartRateZonesNeedAllFiveFloors() {
        val zones = heartRateZonesOf(
            Json.parseToJsonElement(
                """[{"sport":"DEFAULT","maxHeartRateUsed":197,"zone1Floor":108,"zone2Floor":118,"zone3Floor":138,"zone4Floor":158,"zone5Floor":177}]""",
            ),
        )!!
        assertEquals(listOf(108, 118, 138, 158, 177), zones.floors)
        assertNull(heartRateZonesOf(Json.parseToJsonElement("""[{"sport":"DEFAULT","zone1Floor":108}]""")))
    }

    @Test
    fun emptyHrvAndNutritionGiveNothing() {
        assertEquals(emptyList<Any>(), hrvNightsOf(null))
        assertEquals(0, nutritionDayOf(LocalDate.of(2026, 11, 1), obj("""{"mealDetails":[],"loggedFoodsWithServingSizes":[]}""")).items.size)
    }

    /** Runs the parsers over real responses when GARMIN_SAMPLES points at a folder of them; skipped otherwise. */
    @Test
    fun realSamplesParse() {
        val folder = System.getenv("GARMIN_SAMPLES")?.let(::File)?.takeIf { it.isDirectory } ?: return
        fun read(name: String) = File(folder, name).takeIf { it.exists() }?.let { Json.parseToJsonElement(it.readText()) }
        val days = (read("daily-summaries.json") as JsonObject).list("data").mapNotNull { daySummaryOf(it as JsonObject) }
        assertEquals(12, days.size)
        assertEquals(9324, days.first { it.date == LocalDate.of(2026, 10, 28) }.steps)
        val activities = (read("activities.json") as JsonArray).mapNotNull { activityOf(it as JsonObject) }
        assertEquals(19, activities.size)
        assertNotNull(activities.firstOrNull { it.sport == SportGroup.Running })
        assertEquals(3, weightEntriesOf(read("weight-range.json")).size)
        assertNotNull(fitnessAgeOf(read("fitness-age.json")))
        assertEquals(5, heartRateZonesOf(read("hr-zones.json"))!!.floors.size)
        assertEquals(0, (read("sleep-summaries.json") as JsonArray).mapNotNull { sleepNightOf(it) }.size)
    }

    @Test
    fun `a day the watch was not worn has no readings`() {
        val day = daySummaryOf(
            Json.parseToJsonElement(
                """{"calendarDate":"2026-11-01","stress":{"avgLevel":-1,"maxLevel":-1},"heartRate":{"restingValue":-1,"minValue":-1,"maxValue":-2},"respiration":{"avgValue":-1},"pulseOx":{"avgValue":-1}}""",
            ).jsonObject,
        )!!
        assertNull(day.stressAverage)
        assertNull(day.stressMax)
        assertNull(day.restingHeartRate)
        assertNull(day.maxHeartRate)
        assertNull(day.respirationAverage)
        assertNull(day.spo2Average)
    }

    @Test
    fun `body battery floors and worn time are read from the day`() {
        val day = daySummaryOf(
            Json.parseToJsonElement(
                """{"calendarDate":"2026-10-31","bodyBattery":{"chargedValue":2,"drainedValue":0,"latestValue":68,"maxValue":68,"minValue":66},"movement":{"floorsDescended":{"value":4}},"wellnessChronology":{"totalDurationInMillis":46680000}}""",
            ).jsonObject,
        )!!
        assertEquals(68, day.bodyBatteryHigh)
        assertEquals(66, day.bodyBatteryLow)
        assertEquals(68, day.bodyBatteryLatest)
        assertEquals(2, day.bodyBatteryCharged)
        assertEquals(4, day.floorsDown)
        assertEquals(46_680, day.wornSeconds)
    }
}
