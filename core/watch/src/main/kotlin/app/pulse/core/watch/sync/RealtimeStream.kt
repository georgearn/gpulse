package app.pulse.core.watch.sync

import android.util.Log
import app.pulse.core.watch.ble.MultiLinkTransport
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.nio.ByteBuffer
import java.nio.ByteOrder

/** The figures the watch pushes the moment they change, as the original app's real-time data channels do. */
data class LiveFigures(
    val steps: Int? = null,
    val stepGoal: Int? = null,
    val floorsClimbed: Int? = null,
    val floorsDescended: Int? = null,
    val floorsGoal: Int? = null,
    val totalCalories: Int? = null,
    val activeCalories: Int? = null,
    val moderateMinutes: Int? = null,
    val vigorousMinutes: Int? = null,
    val intensityWeek: Int? = null,
    val intensityGoal: Int? = null,
    val heartRate: Int? = null,
    val stress: Int? = null,
    val bodyBattery: Int? = null,
    val updatedAtMillis: Long = 0,
) {
    /** These figures where the watch sent them, otherwise [older]'s: the watch sends each kind of figure on its own. */
    fun over(older: LiveFigures) = LiveFigures(
        steps = steps ?: older.steps,
        stepGoal = stepGoal ?: older.stepGoal,
        floorsClimbed = floorsClimbed ?: older.floorsClimbed,
        floorsDescended = floorsDescended ?: older.floorsDescended,
        floorsGoal = floorsGoal ?: older.floorsGoal,
        totalCalories = totalCalories ?: older.totalCalories,
        activeCalories = activeCalories ?: older.activeCalories,
        moderateMinutes = moderateMinutes ?: older.moderateMinutes,
        vigorousMinutes = vigorousMinutes ?: older.vigorousMinutes,
        intensityWeek = intensityWeek ?: older.intensityWeek,
        intensityGoal = intensityGoal ?: older.intensityGoal,
        heartRate = heartRate ?: older.heartRate,
        stress = stress ?: older.stress,
        bodyBattery = bodyBattery ?: older.bodyBattery,
        updatedAtMillis = updatedAtMillis,
    )
}

/**
 * Subscribes to the watch's real-time characteristics (service 6A4E2500) the way the original app does while it shows
 * live data, and keeps the latest values. Which byte means what is taken from the original's parsers; every raw value
 * is also logged so a wrong reading shows up against what the watch displays.
 */
internal class RealtimeStream(private val transport: MultiLinkTransport, private val scope: CoroutineScope) {

    private val mutableFigures = MutableStateFlow(LiveFigures())
    val figures: StateFlow<LiveFigures> = mutableFigures.asStateFlow()

    suspend fun start() {
        scope.launch {
            for ((service, value) in transport.realtime) {
                val kind = KINDS[service] ?: continue
                Log.d(TAG, "Live $kind: ${value.joinToString("") { "%02x".format(it) }}")
                runCatching { apply(kind, value) }.onFailure { Log.w(TAG, "Live $kind unreadable", it) }
            }
        }
        transport.registerRealtime(KINDS.keys.toList())
    }

    private fun apply(kind: String, value: ByteArray) {
        val buffer = ByteBuffer.wrap(value).order(ByteOrder.LITTLE_ENDIAN)
        fun int(offset: Int): Int? = if (value.size >= offset + 4) buffer.getInt(offset) else null
        fun unsigned(offset: Int): Int? = if (value.size > offset) value[offset].toInt() and 0xFF else null
        fun short(offset: Int): Int? = if (value.size >= offset + 2) buffer.getShort(offset).toInt() else null
        val current = mutableFigures.value
        val next = when (kind) {
            // Steps today and the goal; floors climbed, descended and the goal; calories burned in all and while active.
            "steps" -> current.copy(steps = int(0), stepGoal = int(4))
            "ascent" -> current.copy(floorsClimbed = short(0), floorsDescended = short(2), floorsGoal = short(4))
            "calories" -> current.copy(totalCalories = int(0), activeCalories = int(4))
            // Today's moderate and vigorous minutes, then the week's total (vigorous counted double) and the weekly target.
            "intensity" -> if (value.size >= 6) {
                current.copy(
                    moderateMinutes = buffer.getShort(2).toInt(),
                    vigorousMinutes = buffer.getShort(4).toInt(),
                    intensityWeek = int(6),
                    intensityGoal = int(10),
                )
            } else {
                current
            }
            "heartRate" -> current.copy(heartRate = unsigned(1)?.takeIf { it != 255 && it > 0 })
            // The stress level is the first two bytes (the original reads them as a short). The third byte swings between
            // 30 and 100 while sitting still, so it is not the level; it is left unread.
            "stress" -> current.copy(stress = short(0)?.takeIf { it in 0..100 })
            "bodyBattery" -> current.copy(bodyBattery = unsigned(0)?.takeIf { it in 0..100 })
            else -> current
        }
        mutableFigures.value = next.copy(updatedAtMillis = System.currentTimeMillis())
    }

    private companion object {
        const val TAG = "PulseWatch"
        /** Multi-link service ids from the original's service list. */
        val KINDS: Map<Int, String> = mapOf(
            6 to "heartRate",
            7 to "steps",
            8 to "calories",
            9 to "ascent",
            10 to "intensity",
            13 to "stress",
            20 to "bodyBattery",
        )
    }
}
