package app.pulse.core.watch.fit

import kotlin.math.roundToInt

/** Garmin FIT timestamps count seconds from 1989-12-31T00:00Z. */
internal const val GARMIN_EPOCH_OFFSET_SECONDS = 631_065_600L

internal fun garminToEpochSeconds(garminSeconds: Long): Long = garminSeconds + GARMIN_EPOCH_OFFSET_SECONDS

/** Cumulative counters from a monitoring message (they reset at local midnight on the watch). */
data class MonitorReading(
    val epochSeconds: Long,
    val activityType: Int,
    val steps: Int?,
    val distanceMeters: Double?,
    val activeCalories: Int?,
    /** Moderate / vigorous intensity minutes so far today (cumulative; vigorous counts double towards the weekly goal). */
    val moderateMinutes: Int? = null,
    val vigorousMinutes: Int? = null,
)

data class HeartRateReading(val epochSeconds: Long, val bpm: Int)

data class StressReading(val epochSeconds: Long, val stress: Int?, val bodyBattery: Int?)

data class ValueReading(val epochSeconds: Long, val value: Int)

class MonitorData(
    val readings: List<MonitorReading>,
    val heartRates: List<HeartRateReading>,
    val stress: List<StressReading>,
    val restingKcalPerDay: Int?,
    val respiration: List<ValueReading> = emptyList(),
    val pulseOx: List<ValueReading> = emptyList(),
    /** The watch's own resting heart rate for the day it was measured (monitoring_hr_data), more exact than an estimate. */
    val restingHeartRates: List<ValueReading> = emptyList(),
)

object MonitorDecoder {
    private const val MSG_MONITORING_HR_DATA = 211
    private val restingHeartRateRange = 30..130
    private const val MSG_MONITORING = 55
    private const val MSG_MONITORING_INFO = 103
    private const val MSG_STRESS = 227
    private const val MSG_SPO2 = 269
    private const val MSG_RESPIRATION = 297
    private const val RESPIRATION_SCALE = 100.0
    private val respirationRange = 4..60
    private val pulseOxRange = 70..100

    fun decode(messages: List<FitMessage>): MonitorData {
        val respiration = ArrayList<ValueReading>()
        val pulseOx = ArrayList<ValueReading>()
        val restingHeartRates = ArrayList<ValueReading>()
        val readings = ArrayList<MonitorReading>()
        val heartRates = ArrayList<HeartRateReading>()
        val stress = ArrayList<StressReading>()
        var restingKcal: Int? = null
        var anchor = 0L
        for (message in messages) {
            when (message.globalNumber) {
                MSG_MONITORING_INFO -> {
                    message.int(5)?.takeIf { it in 800..6000 }?.let { restingKcal = it }
                    message.timestamp?.let { anchor = it }
                }
                MSG_MONITORING -> {
                    message.timestamp?.let { anchor = it }
                    val time = message.timestamp
                    val cycles = message.int(3)
                    val distance = message.int(2)
                    val calories = message.int(19)
                    val moderate = message.int(37)
                    val vigorous = message.int(38)
                    if (time != null && (cycles != null || distance != null || calories != null || moderate != null || vigorous != null)) {
                        readings += MonitorReading(
                            epochSeconds = garminToEpochSeconds(time),
                            activityType = message.int(5) ?: 0,
                            steps = cycles,
                            distanceMeters = distance?.let { it / DISTANCE_SCALE },
                            activeCalories = calories,
                            moderateMinutes = moderate,
                            vigorousMinutes = vigorous,
                        )
                    }
                    val short = message.long(26)
                    val bpm = message.int(27)
                    if (short != null && bpm != null && bpm > 0 && anchor != 0L) {
                        heartRates += HeartRateReading(garminToEpochSeconds(expand16(anchor, short)), bpm)
                    }
                }
                MSG_MONITORING_HR_DATA -> {
                    // Field 1 is today's resting heart rate so far; field 0 is the longer-term figure.
                    val time = message.timestamp ?: continue
                    val bpm = (message.int(1) ?: message.int(0))?.takeIf { it in restingHeartRateRange } ?: continue
                    restingHeartRates += ValueReading(garminToEpochSeconds(time), bpm)
                }
                MSG_RESPIRATION -> {
                    val time = message.timestamp ?: continue
                    val breaths = message.long(0)?.let { (it / RESPIRATION_SCALE).toInt() }?.takeIf { it in respirationRange } ?: continue
                    respiration += ValueReading(garminToEpochSeconds(time), breaths)
                }
                MSG_SPO2 -> {
                    val time = message.timestamp ?: continue
                    val percent = message.int(0)?.takeIf { it in pulseOxRange } ?: continue
                    pulseOx += ValueReading(garminToEpochSeconds(time), percent)
                }
                MSG_STRESS -> {
                    val time = message.long(1) ?: continue
                    val value = message.int(0)?.takeIf { it in 0..100 }
                    val battery = message.int(3)?.takeIf { it in 0..100 }
                    stress += StressReading(garminToEpochSeconds(time), value, battery)
                }
            }
        }
        return MonitorData(readings, heartRates, stress, restingKcal, respiration, pulseOx, restingHeartRates)
    }

    /** timestamp_16 carries the low 16 bits of the timestamp; rebuild it relative to the last full one. */
    private fun expand16(anchor: Long, low16: Long): Long {
        var full = (anchor and 0xFFFFL.inv()) or (low16 and 0xFFFF)
        if (full < anchor) full += 0x10000
        return full
    }

    private const val DISTANCE_SCALE = 100.0
}

data class ActivityRecord(
    val epochSeconds: Long,
    val heartRate: Int?,
    val speedMetersPerSecond: Double?,
    val distanceMeters: Double?,
    val latitude: Double?,
    val longitude: Double?,
    val altitudeMeters: Double?,
    val power: Int? = null,
    val bodyBattery: Int? = null,
)

data class ActivityLap(val durationSeconds: Double, val distanceMeters: Double, val averageHeartRate: Int?)

class ParsedActivity(
    val startEpochSeconds: Long,
    val sport: Int,
    val subSport: Int,
    val elapsedSeconds: Int,
    val timerSeconds: Int,
    val distanceMeters: Double,
    val calories: Int?,
    val averageHeartRate: Int?,
    val maxHeartRate: Int?,
    val ascentMeters: Int,
    val aerobicEffect: Double?,
    val anaerobicEffect: Double?,
    val name: String?,
    val records: List<ActivityRecord>,
    val laps: List<ActivityLap>,
    /** Steps per minute. */
    val averageCadence: Int? = null,
    val maxCadence: Int? = null,
    val averagePower: Int? = null,
    val maxPower: Int? = null,
    val descentMeters: Int? = null,
    /** Seconds per kilometre at the fastest speed. */
    val bestPaceSeconds: Int? = null,
    val strideMeters: Double? = null,
    /** Percent. */
    val verticalRatio: Double? = null,
    val verticalOscillationCm: Double? = null,
    val groundContactMs: Int? = null,
    val lapCount: Int = 0,
    val normalizedPower: Int? = null,
    /** Degrees Celsius. */
    val averageTemperature: Int? = null,
) {
    /**
     * How much body battery the workout used, as a negative number like Garmin Connect shows it: the level at the end
     * minus the level at the start, from the body battery the watch writes with each record.
     */
    val bodyBatteryChange: Int?
        get() {
            val levels = records.mapNotNull { it.bodyBattery }
            return if (levels.size >= 2) levels.last() - levels.first() else null
        }
}

object ActivityDecoder {
    private const val MSG_RECORD = 20
    private const val MSG_LAP = 19
    private const val MSG_SESSION = 18
    private const val SEMICIRCLE = 11_930_464.7111111 // 2^31 / 180

    fun decode(messages: List<FitMessage>): ParsedActivity? {
        val session = messages.firstOrNull { it.globalNumber == MSG_SESSION } ?: return null
        val start = session.long(2) ?: session.timestamp ?: return null
        val records = messages.filter { it.globalNumber == MSG_RECORD }.mapNotNull { record ->
            val time = record.timestamp ?: return@mapNotNull null
            val altitude = (record.long(78) ?: record.long(2))?.let { it / ALTITUDE_SCALE - ALTITUDE_OFFSET }
            ActivityRecord(
                epochSeconds = garminToEpochSeconds(time),
                heartRate = record.int(3),
                speedMetersPerSecond = (record.long(73) ?: record.long(6))?.let { it / SPEED_SCALE },
                distanceMeters = record.long(5)?.let { it / DISTANCE_SCALE },
                latitude = record.long(0)?.let { it / SEMICIRCLE },
                longitude = record.long(1)?.let { it / SEMICIRCLE },
                altitudeMeters = altitude,
                power = record.int(7),
                bodyBattery = record.int(143)?.takeIf { it in 0..100 },
            )
        }
        val laps = messages.filter { it.globalNumber == MSG_LAP }.map { lap ->
            ActivityLap(
                durationSeconds = (lap.long(8) ?: lap.long(7) ?: 0L) / TIME_SCALE,
                distanceMeters = (lap.long(9) ?: 0L) / DISTANCE_SCALE,
                averageHeartRate = lap.int(15),
            )
        }
        return ParsedActivity(
            startEpochSeconds = garminToEpochSeconds(start),
            sport = session.int(5) ?: 0,
            subSport = session.int(6) ?: 0,
            elapsedSeconds = ((session.long(7) ?: 0L) / TIME_SCALE).toInt(),
            timerSeconds = ((session.long(8) ?: session.long(7) ?: 0L) / TIME_SCALE).toInt(),
            distanceMeters = (session.long(9) ?: 0L) / DISTANCE_SCALE,
            calories = session.int(11),
            averageHeartRate = session.int(16),
            maxHeartRate = session.int(17),
            ascentMeters = session.int(22) ?: 0,
            aerobicEffect = session.int(24)?.let { it / EFFECT_SCALE },
            anaerobicEffect = session.int(137)?.let { it / EFFECT_SCALE },
            name = session.text(110),
            // Each of these session fields was matched against the figures Garmin Connect shows for the same runs.
            averageCadence = session.long(18)?.let { ((it + (session.long(92) ?: 0L) / FRACTION_SCALE) * 2).roundToInt() },
            maxCadence = session.long(19)?.let { (it * 2).toInt() },
            averagePower = session.int(20),
            maxPower = session.int(21),
            descentMeters = session.int(23),
            bestPaceSeconds = (session.long(125) ?: session.long(15))?.takeIf { it > 0 }?.let { (1_000_000.0 / it).roundToInt() },
            strideMeters = session.long(134)?.let { it / STRIDE_SCALE },
            verticalRatio = session.long(132)?.let { it / PERCENT_SCALE },
            verticalOscillationCm = session.long(89)?.let { it / PERCENT_SCALE },
            groundContactMs = session.long(91)?.let { (it / GROUND_CONTACT_SCALE).roundToInt() },
            lapCount = session.int(26) ?: laps.size,
            normalizedPower = session.int(34)?.takeIf { it in 1..MAX_POWER },
            averageTemperature = session.int(57)?.takeIf { it in TEMPERATURE_RANGE },
            records = records,
            laps = laps,
        )
    }

    private const val MAX_POWER = 3_000
    private val TEMPERATURE_RANGE = -40..60
    private const val TIME_SCALE = 1000.0
    private const val DISTANCE_SCALE = 100.0
    private const val SPEED_SCALE = 1000.0
    private const val ALTITUDE_SCALE = 5.0
    private const val ALTITUDE_OFFSET = 500.0
    private const val EFFECT_SCALE = 10.0
    private const val FRACTION_SCALE = 128.0
    private const val STRIDE_SCALE = 10_000.0
    private const val PERCENT_SCALE = 100.0
    private const val GROUND_CONTACT_SCALE = 10.0
}
