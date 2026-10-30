package app.pulse.core.watch.sync

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/**
 * The most steps the watch pushed over the live link on each day. The watch's monitoring files can stay closed for days,
 * and the live channel only knows today, so without this a day whose file never arrives would read as zero steps.
 * Step counts only grow through a day, so the highest figure seen is the best one; it is only ever a lower bound for
 * the monitoring files, which win when they hold more.
 */
internal class LiveStepLedger(context: Context) {
    private val store = context.getSharedPreferences("live_steps", Context.MODE_PRIVATE)
    private val mutable = MutableStateFlow(load())

    val byDay: StateFlow<Map<LocalDate, Int>> = mutable.asStateFlow()

    private fun load(): Map<LocalDate, Int> = store.all.mapNotNull { (key, value) ->
        val date = runCatching { LocalDate.parse(key) }.getOrNull()
        val steps = value as? Int
        if (date != null && steps != null) date to steps else null
    }.toMap()

    @Synchronized
    fun record(steps: Int, atMillis: Long) {
        if (steps <= 0) return
        val date = Instant.ofEpochMilli(atMillis).atZone(ZoneId.systemDefault()).toLocalDate()
        val known = mutable.value
        if ((known[date] ?: 0) >= steps) return
        val next = (known + (date to steps)).filterKeys { it.isAfter(LocalDate.now().minusDays(KEEP_DAYS)) }
        store.edit().clear().apply { next.forEach { (day, count) -> putInt(day.toString(), count) } }.apply()
        mutable.value = next
    }

    private companion object {
        const val KEEP_DAYS = 120L
    }
}
