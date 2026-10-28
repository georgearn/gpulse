package app.pulse.core.watch.weather

import app.pulse.core.model.WeatherReport
import app.pulse.core.watch.protocol.ByteWriter

/**
 * The weather in the watch's own format: standard FIT records of the "weather_conditions" message (global message
 * 128), the same layout the original app sends. One definition describes every record; fields a kind of report has no
 * use for carry the FIT "invalid" value.
 */
internal object WeatherFit {
    private const val GLOBAL_MESSAGE = 128
    private const val LOCATION_BYTES = 20

    // FIT base types.
    private const val ENUM = 0x00
    private const val SINT8 = 0x01
    private const val UINT8 = 0x02
    private const val STRING = 0x07
    private const val UINT16 = 0x84
    private const val SINT32 = 0x85
    private const val UINT32 = 0x86

    private const val REPORT_CURRENT = 0
    private const val REPORT_HOURLY = 1
    private const val REPORT_DAILY = 2

    private const val SEMICIRCLES_PER_DEGREE = 2_147_483_648.0 / 180.0
    private const val GARMIN_EPOCH_OFFSET = 631_065_600L
    private const val WIND_SCALE = 1000
    private const val INVALID_ENUM = 0xFF
    private const val INVALID_SINT8 = 0x7F
    private const val INVALID_UINT8 = 0xFF
    private const val INVALID_UINT16 = 0xFFFF
    private const val INVALID_UINT32 = 0xFFFFFFFFL

    private class Field(val number: Int, val size: Int, val type: Int)

    private val fields = listOf(
        Field(253, 4, UINT32), // timestamp
        Field(0, 1, ENUM), // weather_report
        Field(1, 1, SINT8), // temperature
        Field(2, 1, ENUM), // condition
        Field(3, 2, UINT16), // wind_direction
        Field(4, 2, UINT16), // wind_speed, m/s x 1000
        Field(5, 1, UINT8), // precipitation_probability
        Field(6, 1, SINT8), // temperature_feels_like
        Field(7, 1, UINT8), // relative_humidity
        Field(8, LOCATION_BYTES, STRING), // location
        Field(9, 4, UINT32), // observed_at_time
        Field(10, 4, SINT32), // observed_location_lat
        Field(11, 4, SINT32), // observed_location_long
        Field(12, 1, ENUM), // day_of_week
        Field(13, 1, SINT8), // high_temperature
        Field(14, 1, SINT8), // low_temperature
        Field(15, 1, SINT8), // dew_point
    )

    /** The record that tells the watch how the data records are laid out (sent in its own message). */
    fun definition(): ByteArray {
        val out = ByteWriter().u8(0x40).u8(0).u8(0).u16(GLOBAL_MESSAGE).u8(fields.size)
        fields.forEach { out.u8(it.number).u8(it.size).u8(it.type) }
        return out.toByteArray()
    }

    /** One data record per moment: now, each forecast hour, each forecast day. */
    fun records(report: WeatherReport, nowSeconds: Long): List<ByteArray> {
        val place = report.place.toByteArray(Charsets.UTF_8).let { if (it.size >= LOCATION_BYTES) it.copyOf(LOCATION_BYTES - 1) else it }
        val observed = garmin(nowSeconds)
        val lat = (report.latitude * SEMICIRCLES_PER_DEGREE).toLong().coerceIn(Int.MIN_VALUE.toLong(), Int.MAX_VALUE.toLong())
        val lon = (report.longitude * SEMICIRCLES_PER_DEGREE).toLong().coerceIn(Int.MIN_VALUE.toLong(), Int.MAX_VALUE.toLong())

        fun record(
            kind: Int,
            time: Long,
            temperature: Int?,
            condition: Int,
            windDirection: Int?,
            windSpeed: Double?,
            chance: Int?,
            feelsLike: Int?,
            humidity: Int?,
            dayOfWeek: Int?,
            high: Int?,
            low: Int?,
            dewPoint: Int?,
        ): ByteArray {
            val w = ByteWriter().u8(0)
            w.u32(garmin(time))
            w.u8(kind)
            w.u8(temperature?.let(::sint8) ?: INVALID_SINT8)
            w.u8(condition)
            w.u16(windDirection ?: INVALID_UINT16)
            w.u16(windSpeed?.let { (it * WIND_SCALE).toInt().coerceIn(0, INVALID_UINT16 - 1) } ?: INVALID_UINT16)
            w.u8(chance?.coerceIn(0, 100) ?: INVALID_UINT8)
            w.u8(feelsLike?.let(::sint8) ?: INVALID_SINT8)
            w.u8(humidity?.coerceIn(0, 100) ?: INVALID_UINT8)
            w.bytes(place).bytes(ByteArray(LOCATION_BYTES - place.size))
            w.u32(observed)
            w.u32(lat).u32(lon)
            w.u8(dayOfWeek ?: INVALID_ENUM)
            w.u8(high?.let(::sint8) ?: INVALID_SINT8)
            w.u8(low?.let(::sint8) ?: INVALID_SINT8)
            w.u8(dewPoint?.let(::sint8) ?: INVALID_SINT8)
            return w.toByteArray()
        }

        val now = report.current
        val rows = ArrayList<ByteArray>()
        rows += record(
            REPORT_CURRENT, nowSeconds, now.temperature, now.condition, now.windDirection, now.windSpeed,
            now.precipitationChance, now.feelsLike, now.humidity, null, report.daily.firstOrNull()?.high, report.daily.firstOrNull()?.low, now.dewPoint,
        )
        report.hourly.forEach {
            rows += record(
                REPORT_HOURLY, it.time, it.temperature, it.condition, it.windDirection, it.windSpeed,
                it.precipitationChance, it.feelsLike, it.humidity, null, null, null, it.dewPoint,
            )
        }
        report.daily.forEach {
            rows += record(REPORT_DAILY, it.time, null, it.condition, null, null, it.precipitationChance, null, null, it.dayOfWeek, it.high, it.low, null)
        }
        return rows
    }

    private fun garmin(epochSeconds: Long): Long = (epochSeconds - GARMIN_EPOCH_OFFSET).coerceIn(0, INVALID_UINT32 - 1)

    private fun sint8(value: Int): Int = value.coerceIn(-127, 126) and 0xFF
}
