package app.pulse.core.watch.notify

import java.util.concurrent.ConcurrentHashMap

/**
 * Things the phone has offered the watch to pull in chunks over the data transfer service: notification pictures and
 * big web answers. Only the newest few are kept, since the watch collects each one right after being told about it.
 */
internal class DataTransfers {
    private val items = ConcurrentHashMap<Int, ByteArray>()
    private var next = 1

    /** Stores [data] and returns the id the watch uses to ask for it. */
    @Synchronized
    fun register(data: ByteArray): Int {
        val id = next++
        items[id] = data
        if (items.size > KEPT) items.keys.minOrNull()?.let(items::remove)
        return id
    }

    fun get(id: Int): ByteArray? = items[id]

    private companion object {
        const val KEPT = 16
    }
}
