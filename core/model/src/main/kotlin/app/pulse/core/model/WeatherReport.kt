package app.pulse.core.model

/** One moment of weather in the units the watch's weather message uses: degrees Celsius, metres per second. */
data class WeatherPoint(
    /** Seconds since 1970. */
    val time: Long,
    val temperature: Int,
    val feelsLike: Int,
    /** The watch's weather status code (0 clear, 1 partly cloudy, 3 rain, 4 snow...). */
    val condition: Int,
    val windDirection: Int,
    val windSpeed: Double,
    /** Chance of rain or snow, in percent. */
    val precipitationChance: Int,
    val humidity: Int,
    val dewPoint: Int,
)

data class DailyWeather(
    val time: Long,
    /** 0 is Sunday, as in the watch's message. */
    val dayOfWeek: Int,
    val high: Int,
    val low: Int,
    val condition: Int,
    val precipitationChance: Int,
)

data class WeatherReport(
    val place: String,
    val latitude: Double,
    val longitude: Double,
    val current: WeatherPoint,
    val hourly: List<WeatherPoint>,
    val daily: List<DailyWeather>,
)

/**
 * Where the watch's weather requests go. The watch link lives in one module and the weather source in the app, so the
 * app registers its source here; [provider] is given the position the watch sent, if any.
 */
object WeatherBridge {
    @Volatile
    var provider: (suspend (watchLatitude: Double?, watchLongitude: Double?) -> WeatherReport?)? = null
}
