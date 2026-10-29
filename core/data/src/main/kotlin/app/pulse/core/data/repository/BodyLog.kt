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
import kotlinx.serialization.json.Json
import java.io.File
import java.time.LocalDate
import java.time.LocalDateTime
import javax.inject.Inject
import javax.inject.Singleton

@Serializable
internal data class WeightEntry(val atIso: String, val kg: Double)

@Serializable
internal data class WaterEntry(val atIso: String, val ml: Int)

@Serializable
internal data class BodyLog(val weights: List<WeightEntry> = emptyList(), val water: List<WaterEntry> = emptyList())

/** Weight and water entered by hand (or imported from a Garmin weight export); nothing on the watch supplies these. */
@Singleton
internal class BodyLogStore @Inject constructor(
    @ApplicationContext context: Context,
) {
    private val file = File(context.filesDir, FILE_NAME)
    private val mutex = Mutex()
    private val state = MutableStateFlow(readFromDisk())
    val log: StateFlow<BodyLog> = state.asStateFlow()

    suspend fun addWeight(entry: WeightEntry) = update { it.copy(weights = (it.weights + entry).sortedBy { w -> w.atIso }) }

    suspend fun addWeights(entries: List<WeightEntry>): Int = mutex.withLock {
        val known = state.value.weights.map { it.atIso }.toSet()
        val fresh = entries.filter { it.atIso !in known }
        if (fresh.isNotEmpty()) write(state.value.copy(weights = (state.value.weights + fresh).sortedBy { it.atIso }))
        fresh.size
    }

    suspend fun addWater(entry: WaterEntry) = update { it.copy(water = it.water + entry) }

    private suspend fun update(transform: (BodyLog) -> BodyLog) = mutex.withLock { write(transform(state.value)) }

    private suspend fun write(next: BodyLog) {
        withContext(Dispatchers.IO) { file.writeText(json.encodeToString(BodyLog.serializer(), next)) }
        state.value = next
    }

    private fun readFromDisk(): BodyLog =
        runCatching { json.decodeFromString(BodyLog.serializer(), file.readText()) }.getOrDefault(BodyLog())

    private companion object {
        const val FILE_NAME = "body_log.json"
        val json = Json { ignoreUnknownKeys = true }
    }
}

internal class BodyLogRepositoryImpl @Inject constructor(
    private val store: BodyLogStore,
) : BodyLogRepository {
    override suspend fun logWeight(kg: Double) = store.addWeight(WeightEntry(LocalDateTime.now().withNano(0).toString(), kg))

    override suspend fun addWater(ml: Int) = store.addWater(WaterEntry(LocalDateTime.now().withNano(0).toString(), ml))
}

/** Water drunk on [date] in millilitres. */
internal fun BodyLog.waterOn(date: LocalDate): Int = water.filter { it.atIso.startsWith(date.toString()) }.sumOf { it.ml }

/** Reads the Garmin Connect weight export: a date line, then one line per weigh-in. */
internal object GarminWeightParser {
    private val dateLine = Regex("""^\s*"?\s*([^\s",]+)\s+(\d{1,2}),\s*(\d{4})""")
    private val timeLine = Regex("""^\s*(\d{1,2}):(\d{2})\s*([AP]M)\s*,\s*([\d.,]+)""", RegexOption.IGNORE_CASE)
    private val months = listOf("jan", "feb", "mar", "apr", "may", "jun", "jul", "aug", "sep", "oct", "nov", "dec")
    private val monthsRu = listOf("янв", "фев", "мар", "апр", "май", "июн", "июл", "авг", "сен", "окт", "ноя", "дек")

    fun parse(text: String): List<WeightEntry> {
        val entries = ArrayList<WeightEntry>()
        var date: LocalDate? = null
        for (line in text.lineSequence()) {
            val dateMatch = dateLine.find(line)
            if (dateMatch != null) {
                val month = monthIndex(dateMatch.groupValues[1])
                if (month != null) {
                    date = runCatching { LocalDate.of(dateMatch.groupValues[3].toInt(), month, dateMatch.groupValues[2].toInt()) }.getOrNull()
                }
                continue
            }
            val time = timeLine.find(line) ?: continue
            val day = date ?: continue
            var hour = time.groupValues[1].toInt() % HALF_DAY
            if (time.groupValues[3].equals("PM", ignoreCase = true)) hour += HALF_DAY
            val kg = time.groupValues[4].replace(',', '.').toDoubleOrNull() ?: continue
            entries += WeightEntry(day.atTime(hour, time.groupValues[2].toInt()).toString(), kg)
        }
        return entries
    }

    private fun monthIndex(name: String): Int? {
        val key = name.lowercase().take(MONTH_PREFIX)
        val index = months.indexOf(key).takeIf { it >= 0 } ?: monthsRu.indexOf(key).takeIf { it >= 0 }
        return index?.plus(1)
    }

    private const val HALF_DAY = 12
    private const val MONTH_PREFIX = 3
}
