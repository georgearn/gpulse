package app.pulse.core.data.repository

import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import java.io.File
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.roundToInt

/** A workout taken from a Garmin Connect "Activities.csv" export (history the watch no longer lists). */
@Serializable
internal data class ImportedWorkoutRecord(
    val id: String,
    val type: String,
    val title: String,
    val startedAtIso: String,
    val durationSeconds: Int,
    val distanceMeters: Int?,
    val calories: Int?,
    val averageHeartRate: Int?,
    val maxHeartRate: Int?,
    val aerobicEffect: Double?,
    val ascentMeters: Int?,
    val steps: Int? = null,
    val bestPaceSeconds: Int? = null,
    val averageCadence: Int? = null,
    val maxCadence: Int? = null,
    val strideMeters: Double? = null,
    val verticalRatio: Double? = null,
    val verticalOscillationCm: Double? = null,
    val groundContactMs: Int? = null,
    val averagePower: Int? = null,
    val maxPower: Int? = null,
    val bodyBatteryDrop: Int? = null,
    val descentMeters: Int? = null,
    val lapCount: Int? = null,
)

@Singleton
internal class ImportedWorkoutStore @Inject constructor(
    @ApplicationContext context: Context,
) {
    private val file = File(context.filesDir, FILE_NAME)
    private val mutex = Mutex()
    private val state = MutableStateFlow(readFromDisk())
    val records: StateFlow<List<ImportedWorkoutRecord>> = state.asStateFlow()

    /** Adds new records and refreshes ones already imported; returns how many were new. */
    suspend fun addNew(incoming: List<ImportedWorkoutRecord>): Int = mutex.withLock {
        val known = state.value.map { it.id }.toSet()
        val incomingIds = incoming.map { it.id }.toSet()
        write(state.value.filter { it.id !in incomingIds } + incoming)
        incoming.count { it.id !in known }
    }

    suspend fun replaceAll(records: List<ImportedWorkoutRecord>) = mutex.withLock { write(records) }

    private suspend fun write(next: List<ImportedWorkoutRecord>) {
        withContext(Dispatchers.IO) { file.writeText(json.encodeToString(serializer, next)) }
        state.value = next
    }

    private fun readFromDisk(): List<ImportedWorkoutRecord> =
        runCatching { json.decodeFromString(serializer, file.readText()) }.getOrDefault(emptyList())

    companion object {
        private const val FILE_NAME = "imported_workouts.json"
        internal val json = Json { ignoreUnknownKeys = true }
        internal val serializer = ListSerializer(ImportedWorkoutRecord.serializer())
    }
}

/** Weekly resting heart rate points from the Garmin Connect "resting heart rate" export. */
@Serializable
internal data class RestingHeartRatePoint(val date: String, val bpm: Int)

@Singleton
internal class ImportedRestingHeartRateStore @Inject constructor(
    @ApplicationContext context: Context,
) {
    private val file = File(context.filesDir, FILE_NAME)
    private val mutex = Mutex()
    private val state = MutableStateFlow(readFromDisk())
    val points: StateFlow<List<RestingHeartRatePoint>> = state.asStateFlow()

    suspend fun addAll(incoming: List<RestingHeartRatePoint>): Int = mutex.withLock {
        val known = state.value.map { it.date }.toSet()
        val merged = (state.value.filter { old -> incoming.none { it.date == old.date } } + incoming).sortedBy { it.date }
        withContext(Dispatchers.IO) { file.writeText(json.encodeToString(serializer, merged)) }
        state.value = merged
        incoming.count { it.date !in known }
    }

    private fun readFromDisk(): List<RestingHeartRatePoint> =
        runCatching { json.decodeFromString(serializer, file.readText()) }.getOrDefault(emptyList())

    private companion object {
        const val FILE_NAME = "imported_resting_hr.json"
        val json = Json { ignoreUnknownKeys = true }
        val serializer = ListSerializer(RestingHeartRatePoint.serializer())
    }
}

@Serializable
internal data class DatedValue(val date: String, val value: Int, val goal: Int? = null)

/** Step totals from a Garmin export: one value per day when [periodDays] is 1, per week when it is 7. */
@Serializable
internal data class StepsSeries(val periodDays: Int = 7, val points: List<DatedValue> = emptyList())

internal abstract class ImportedSeriesStore(context: Context, fileName: String) {
    private val file = File(context.filesDir, fileName)
    private val mutex = Mutex()
    private val state = MutableStateFlow(readFromDisk())
    val series: StateFlow<StepsSeries> = state.asStateFlow()

    suspend fun replace(next: StepsSeries) = mutex.withLock {
        withContext(Dispatchers.IO) { file.writeText(json.encodeToString(StepsSeries.serializer(), next)) }
        state.value = next
    }

    private fun readFromDisk(): StepsSeries =
        runCatching { json.decodeFromString(StepsSeries.serializer(), file.readText()) }.getOrDefault(StepsSeries())

    private companion object {
        val json = Json { ignoreUnknownKeys = true }
    }
}

@Singleton
internal class ImportedStepsStore @Inject constructor(
    @ApplicationContext context: Context,
) : ImportedSeriesStore(context, "imported_steps.json")

/** Floors climbed per day, from a Garmin export. */
@Singleton
internal class ImportedFloorsStore @Inject constructor(
    @ApplicationContext context: Context,
) : ImportedSeriesStore(context, "imported_floors.json")

/** Average stress per day from the Garmin "stress" export; days without a reading were exported as -1 and are dropped. */
@Singleton
internal class ImportedStressStore @Inject constructor(
    @ApplicationContext context: Context,
) : ImportedSeriesStore(context, "imported_stress.json")

/** The goal Garmin had set on [date], or the latest earlier one: goals adapt to recent activity. */
internal fun StepsSeries.goalOn(date: java.time.LocalDate): Int? =
    points.filter { it.goal != null && !java.time.LocalDate.parse(it.date).isAfter(date) }.maxByOrNull { it.date }?.goal

/** The per-day values, or nothing when the export only had weekly totals. */
internal fun StepsSeries.daily(): Map<java.time.LocalDate, Int> =
    if (periodDays == 1) points.associate { java.time.LocalDate.parse(it.date) to it.value } else emptyMap()

/** Fitness age history and VO2 max taken from Garmin Connect exports. */
@Serializable
internal data class FitnessProfile(
    val fitnessAge: List<RestingHeartRatePoint> = emptyList(),
    val vo2Max: Double? = null,
)

@Singleton
internal class ImportedFitnessStore @Inject constructor(
    @ApplicationContext context: Context,
) {
    private val file = File(context.filesDir, FILE_NAME)
    private val mutex = Mutex()
    private val state = MutableStateFlow(readFromDisk())
    val profile: StateFlow<FitnessProfile> = state.asStateFlow()

    suspend fun update(transform: (FitnessProfile) -> FitnessProfile) = mutex.withLock {
        val next = transform(state.value)
        withContext(Dispatchers.IO) { file.writeText(json.encodeToString(FitnessProfile.serializer(), next)) }
        state.value = next
    }

    private fun readFromDisk(): FitnessProfile =
        runCatching { json.decodeFromString(FitnessProfile.serializer(), file.readText()) }.getOrDefault(FitnessProfile())

    private companion object {
        const val FILE_NAME = "imported_fitness.json"
        val json = Json { ignoreUnknownKeys = true }
    }
}

/** Parses the Garmin Connect export by column position, so the header language does not matter. */
internal object GarminCsvParser {
    private val dateFormat = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss")
    private val weeklyDateFormat = DateTimeFormatter.ofPattern("MM/dd/yyyy")

    /** The resting-heart-rate export has an empty first header cell and two columns. */
    fun isRestingHeartRate(text: String): Boolean = isWeeklySeries(text) && secondLine(text).contains('/')

    /** Weekly series with ISO dates and a single value: the fitness-age export. */
    fun isFitnessAge(text: String): Boolean = isWeeklySeries(text) && !secondLine(text).contains('/')

    /** Two lines: a header mentioning VO2 and "name,value". */
    fun isVo2Max(text: String): Boolean = text.removePrefix(BOM).lineSequence().firstOrNull()?.contains("VO") == true

    fun parseVo2Max(text: String): Double? =
        text.removePrefix(BOM).lineSequence().drop(1).firstOrNull()?.split(',')?.getOrNull(1)?.trim()?.toDoubleOrNull()

    fun parseFitnessAge(text: String): List<RestingHeartRatePoint> =
        text.removePrefix(BOM).lineSequence().drop(1).mapNotNull { line ->
            val cells = line.split(',')
            val date = runCatching { java.time.LocalDate.parse(cells[0].trim()) }.getOrNull() ?: return@mapNotNull null
            val age = cells.getOrNull(1)?.trim()?.toIntOrNull()?.takeIf { it in 10..99 } ?: return@mapNotNull null
            RestingHeartRatePoint(date.toString(), age)
        }.toList()

    /** `MM/dd/yyyy,value` rows; the spacing between dates tells daily from weekly data. */
    fun parseSteps(text: String, goalColumn: Int = 2): StepsSeries {
        val points = text.removePrefix(BOM).lineSequence().drop(1).mapNotNull { line ->
            val cells = line.split(',')
            val date = runCatching { java.time.LocalDate.parse(cells[0].trim(), weeklyDateFormat) }.getOrNull() ?: return@mapNotNull null
            val value = cells.getOrNull(1)?.trim()?.toDoubleOrNull()?.roundToInt() ?: return@mapNotNull null
            DatedValue(date.toString(), value, cells.getOrNull(goalColumn)?.trim()?.toDoubleOrNull()?.roundToInt())
        }.sortedBy { it.date }.toList()
        val gaps = points.zipWithNext { a, b ->
            java.time.temporal.ChronoUnit.DAYS.between(java.time.LocalDate.parse(a.date), java.time.LocalDate.parse(b.date))
        }.filter { it > 0 }
        return StepsSeries(periodDays = if ((gaps.minOrNull() ?: WEEK_DAYS) <= 1) 1 else WEEK_DAYS.toInt(), points = points)
    }

    private const val WEEK_DAYS = 7L

    private fun isWeeklySeries(text: String): Boolean = text.removePrefix(BOM).lineSequence().firstOrNull()?.startsWith(",") == true

    private fun secondLine(text: String): String = text.removePrefix(BOM).lineSequence().drop(1).firstOrNull().orEmpty()

    fun parseRestingHeartRate(text: String): List<RestingHeartRatePoint> =
        text.removePrefix(BOM).lineSequence().drop(1).mapNotNull { line ->
            val cells = line.split(',')
            if (cells.size < 2) return@mapNotNull null
            val date = runCatching { java.time.LocalDate.parse(cells[0].trim(), weeklyDateFormat) }.getOrNull() ?: return@mapNotNull null
            val bpm = cells[1].trim().toDoubleOrNull()?.roundToInt()?.takeIf { it in 30..120 } ?: return@mapNotNull null
            RestingHeartRatePoint(date.toString(), bpm)
        }.toList()

    fun parse(text: String): List<ImportedWorkoutRecord> =
        text.removePrefix(BOM).lineSequence().drop(1).filter { it.isNotBlank() }.mapNotNull { parseRow(splitRow(it)) }.toList()

    private fun parseRow(cells: List<String>): ImportedWorkoutRecord? {
        if (cells.size <= COL_ASCENT) return null
        val start = runCatching { LocalDateTime.parse(cells[COL_DATE].trim(), dateFormat) }.getOrNull() ?: return null
        val duration = seconds(cells[COL_TIME]) ?: return null
        val distanceKm = number(cells[COL_DISTANCE])
        return ImportedWorkoutRecord(
            id = "g-$start",
            type = typeOf(cells[COL_TYPE]),
            title = cells[COL_TITLE].trim(),
            startedAtIso = start.toString(),
            durationSeconds = duration,
            distanceMeters = distanceKm?.takeIf { it > 0 }?.let { (it * METERS_PER_KM).roundToInt() },
            calories = number(cells[COL_CALORIES])?.roundToInt(),
            averageHeartRate = number(cells[COL_AVG_HR])?.roundToInt(),
            maxHeartRate = number(cells[COL_MAX_HR])?.roundToInt(),
            aerobicEffect = number(cells[COL_TE]),
            ascentMeters = number(cells[COL_ASCENT])?.roundToInt(),
            steps = cells.getOrNull(COL_STEPS)?.let { number(it) }?.roundToInt(),
            bestPaceSeconds = cells.getOrNull(COL_BEST_PACE)?.let { paceSeconds(it) },
            averageCadence = cells.getOrNull(COL_AVG_CADENCE)?.let { number(it) }?.roundToInt(),
            maxCadence = cells.getOrNull(COL_MAX_CADENCE)?.let { number(it) }?.roundToInt(),
            strideMeters = cells.getOrNull(COL_STRIDE)?.let { number(it) },
            verticalRatio = cells.getOrNull(COL_VERTICAL_RATIO)?.let { number(it) },
            verticalOscillationCm = cells.getOrNull(COL_VERTICAL_OSCILLATION)?.let { number(it) },
            groundContactMs = cells.getOrNull(COL_GROUND_CONTACT)?.let { number(it) }?.roundToInt(),
            averagePower = cells.getOrNull(COL_AVG_POWER)?.let { number(it) }?.roundToInt(),
            maxPower = cells.getOrNull(COL_MAX_POWER)?.let { number(it) }?.roundToInt(),
            bodyBatteryDrop = cells.getOrNull(COL_BODY_BATTERY)?.let { number(it.trim('\'')) }?.roundToInt(),
            descentMeters = cells.getOrNull(COL_DESCENT)?.let { number(it) }?.roundToInt(),
            lapCount = cells.getOrNull(COL_LAPS)?.let { number(it) }?.roundToInt(),
        )
    }

    /** "5:09" (minutes:seconds per km) to seconds. */
    private fun paceSeconds(cell: String): Int? {
        val parts = cell.trim().split(':')
        if (parts.size != 2) return null
        val minutes = parts[0].toIntOrNull() ?: return null
        val seconds = parts[1].toIntOrNull() ?: return null
        return (minutes * SECONDS_PER_MINUTE + seconds).takeIf { it > 0 }
    }

    /** Garmin exports activity names in the account language; show the generic ones in English. */
    fun englishTitle(title: String): String =
        russianNames.fold(title) { text, (russian, english) -> text.replace(russian, english, ignoreCase = true) }.trim()

    private val russianNames = listOf(
        "Беговой тренажер" to "Treadmill run",
        "Гребной тренажер" to "Rowing machine",
        "Силовые тренажеры" to "Strength",
        "Спортзал и фитнес" to "Gym & fitness",
        "Кардио" to "Cardio",
        "Степпер" to "Stepper",
        "Каякинг" to "Kayaking",
        "Ходьба" to "Walk",
        "Бег" to "Run",
    )

    private fun typeOf(label: String): String {
        val text = label.lowercase()
        return when {
            listOf("бег", "run", "treadmill").any { text.contains(it) } -> "Run"
            listOf("hik", "поход").any { text.contains(it) } -> "Hike"
            listOf("ход", "walk").any { text.contains(it) } -> "Walk"
            listOf("вело", "cycl", "bik").any { text.contains(it) } -> "Ride"
            listOf("силов", "strength").any { text.contains(it) } -> "Strength"
            listOf("кардио", "cardio").any { text.contains(it) } -> "Cardio"
            listOf("плав", "swim").any { text.contains(it) } -> "Swim"
            listOf("йога", "yoga").any { text.contains(it) } -> "Yoga"
            listOf("hiit", "интервал").any { text.contains(it) } -> "Hiit"
            listOf("греб", "row").any { text.contains(it) } -> "Rowing"
            listOf("эллип", "ellip").any { text.contains(it) } -> "Elliptical"
            else -> "Other"
        }
    }

    private fun number(cell: String): Double? {
        val clean = cell.trim()
        if (clean.isEmpty() || clean.all { it == '-' }) return null
        return clean.replace(",", "").toDoubleOrNull()
    }

    /** Accepts h:mm:ss, hh:mm:ss.s and mm:ss.s. */
    private fun seconds(cell: String): Int? {
        val parts = cell.trim().split(':')
        if (parts.size !in 2..3) return null
        val numbers = parts.map { it.toDoubleOrNull() ?: return null }
        val total = if (numbers.size == 3) {
            numbers[0] * SECONDS_PER_HOUR + numbers[1] * SECONDS_PER_MINUTE + numbers[2]
        } else {
            numbers[0] * SECONDS_PER_MINUTE + numbers[1]
        }
        return total.roundToInt().takeIf { it > 0 }
    }

    /** Splits one CSV line, honouring double quotes. */
    private fun splitRow(line: String): List<String> {
        val cells = ArrayList<String>()
        val current = StringBuilder()
        var quoted = false
        for (char in line) {
            when {
                char == '"' -> quoted = !quoted
                char == ',' && !quoted -> {
                    cells += current.toString()
                    current.clear()
                }
                else -> current.append(char)
            }
        }
        cells += current.toString()
        return cells
    }

    private const val BOM = "﻿"
    private const val COL_TYPE = 0
    private const val COL_DATE = 1
    private const val COL_TITLE = 3
    private const val COL_DISTANCE = 4
    private const val COL_CALORIES = 5
    private const val COL_TIME = 6
    private const val COL_AVG_HR = 7
    private const val COL_MAX_HR = 8
    private const val COL_TE = 9
    private const val COL_ASCENT = 14
    private const val COL_STEPS = 26
    private const val COL_AVG_CADENCE = 10
    private const val COL_MAX_CADENCE = 11
    private const val COL_BEST_PACE = 13
    private const val COL_DESCENT = 15
    private const val COL_STRIDE = 16
    private const val COL_VERTICAL_RATIO = 17
    private const val COL_VERTICAL_OSCILLATION = 18
    private const val COL_GROUND_CONTACT = 19
    private const val COL_AVG_POWER = 23
    private const val COL_MAX_POWER = 24
    private const val COL_BODY_BATTERY = 29
    private const val COL_LAPS = 32
    private const val METERS_PER_KM = 1_000
    private const val SECONDS_PER_HOUR = 3_600
    private const val SECONDS_PER_MINUTE = 60
}
