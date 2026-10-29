package app.pulse.core.watch.sync

import android.content.Context
import java.time.LocalDate

/**
 * One figure the watch pushes over the live link (heart rate, stress, body battery), kept through the day. The watch's
 * monitoring files can stay closed for days, and the live channel only says where a figure is now; keeping what was seen
 * gives the day a curve. Readings are (seconds since 1970, value), oldest first, and a new day starts a new list.
 *
 * A reading is kept when [minGapSeconds] have passed since the last one; with [onlyWhenChanged] a reading equal to the
 * last one is skipped until [unchangedGapSeconds] have passed.
 */
internal class LiveSeries(
    context: Context,
    name: String,
    private val minGapSeconds: Long,
    private val onlyWhenChanged: Boolean = false,
    private val unchangedGapSeconds: Long = 0,
) {
    private val store = context.getSharedPreferences(name, Context.MODE_PRIVATE)
    private val readings: MutableList<Pair<Long, Int>> = load()

    val samples: List<Pair<Long, Int>> get() = synchronized(readings) { readings.toList() }

    private fun load(): MutableList<Pair<Long, Int>> {
        if (store.getString(DAY_KEY, null) != LocalDate.now().toString()) return ArrayList()
        return store.getString(SAMPLES_KEY, "").orEmpty().split(';').mapNotNull { entry ->
            val parts = entry.split(':')
            val seconds = parts.getOrNull(0)?.toLongOrNull()
            val value = parts.getOrNull(1)?.toIntOrNull()
            if (seconds != null && value != null) seconds to value else null
        }.toMutableList()
    }

    fun record(value: Int, atMillis: Long) {
        val seconds = atMillis / MILLIS_PER_SECOND
        val today = LocalDate.now().toString()
        synchronized(readings) {
            if (store.getString(DAY_KEY, null) != today) readings.clear()
            val last = readings.lastOrNull()
            if (last != null) {
                val gap = seconds - last.first
                if (gap < minGapSeconds) return
                if (onlyWhenChanged && last.second == value && gap < unchangedGapSeconds) return
            }
            readings += seconds to value
            store.edit().putString(DAY_KEY, today)
                .putString(SAMPLES_KEY, readings.joinToString(";") { "${it.first}:${it.second}" })
                .apply()
        }
    }

    private companion object {
        const val DAY_KEY = "day"
        const val SAMPLES_KEY = "samples"
        const val MILLIS_PER_SECOND = 1_000L
    }
}
