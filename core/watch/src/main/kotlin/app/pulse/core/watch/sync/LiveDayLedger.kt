package app.pulse.core.watch.sync

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/**
 * One figure the watch pushed over the live link, kept per day. The watch's monitoring files can stay closed for days,
 * and the live channel only knows today, so without this a day whose file never arrives would read as empty. The kept
 * figure is only a fallback for the monitoring files, which win when they hold more.
 *
 * [Kind.Peak] keeps the highest value seen (counters that only grow, or a day's best); [Kind.Average] keeps the mean of
 * every value seen (a level that moves up and down, like stress).
 */
class LiveDayLedger internal constructor(context: Context, name: String, private val kind: Kind) {
    enum class Kind { Peak, Average }

    private val store = context.getSharedPreferences(name, Context.MODE_PRIVATE)

    // Peak entries are stored as "value", average entries as "sum:count".
    private val entries: MutableMap<LocalDate, Pair<Long, Int>> = load()
    private val mutable = MutableStateFlow(snapshot())

    val byDay: StateFlow<Map<LocalDate, Int>> = mutable.asStateFlow()

    private fun load(): MutableMap<LocalDate, Pair<Long, Int>> {
        val result = HashMap<LocalDate, Pair<Long, Int>>()
        store.all.forEach { (key, raw) ->
            val date = runCatching { LocalDate.parse(key) }.getOrNull() ?: return@forEach
            val parts = (raw as? String)?.split(':') ?: return@forEach
            val sum = parts.getOrNull(0)?.toLongOrNull() ?: return@forEach
            result[date] = sum to (parts.getOrNull(1)?.toIntOrNull() ?: 1)
        }
        return result
    }

    private fun snapshot(): Map<LocalDate, Int> = entries.mapValues { (_, entry) ->
        when (kind) {
            Kind.Peak -> entry.first.toInt()
            Kind.Average -> (entry.first / entry.second.coerceAtLeast(1)).toInt()
        }
    }

    @Synchronized
    fun record(value: Int, atMillis: Long) {
        if (value <= 0) return
        val date = Instant.ofEpochMilli(atMillis).atZone(ZoneId.systemDefault()).toLocalDate()
        val known = entries[date]
        entries[date] = when (kind) {
            Kind.Peak -> if (known != null && known.first >= value) return else value.toLong() to 1
            Kind.Average -> ((known?.first ?: 0L) + value) to ((known?.second ?: 0) + 1)
        }
        val cutoff = LocalDate.now().minusDays(KEEP_DAYS)
        entries.keys.removeAll { it.isBefore(cutoff) }
        store.edit().clear().apply { entries.forEach { (day, entry) -> putString(day.toString(), "${entry.first}:${entry.second}") } }.apply()
        mutable.value = snapshot()
    }

    private companion object {
        const val KEEP_DAYS = 120L
    }
}
