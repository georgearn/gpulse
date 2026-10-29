package app.pulse.sync

import android.util.Log
import app.pulse.core.model.DailyWeather
import app.pulse.core.model.WeatherPoint
import app.pulse.core.model.WeatherReport
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import kotlin.math.abs
import kotlin.math.ln
import kotlin.math.roundToInt

/**
 * Weather for the watch from OpenWeather's free endpoints: current conditions plus the 5-day forecast in 3-hour
 * steps, from which the daily highs and lows are worked out. Answers are kept for a few minutes because the watch asks often.
 */
internal class OpenWeatherClient(private val key: String) {
    private data class Spot(val name: String, val latitude: Double, val longitude: Double)

    private val cities = HashMap<String, Spot>()
    private var cachedFor: String? = null
    private var cachedAt = 0L
    private var cached: WeatherReport? = null

    /** Weather for [city] when one is set, otherwise for the position the watch reported; null when neither is known. */
    suspend fun report(city: String, watchLatitude: Double?, watchLongitude: Double?): WeatherReport? = withContext(Dispatchers.IO) {
        if (key.isBlank()) {
            Log.w(TAG, "No OpenWeather key: add openweather.key to local.properties and rebuild")
            return@withContext null
        }
        val spot = try {
            when {
                city.isNotBlank() -> cities.getOrPut(city.lowercase()) { geocode(city) }
                watchLatitude != null && watchLongitude != null -> Spot("", watchLatitude, watchLongitude)
                else -> null
            }
        } catch (e: Exception) {
            Log.w(TAG, "Could not find the weather place: ${e.message}")
            null
        } ?: return@withContext null
        val cacheKey = "%.2f,%.2f".format(spot.latitude, spot.longitude)
        val now = System.currentTimeMillis()
        if (cacheKey == cachedFor && now - cachedAt < CACHE_MS) cached?.let { return@withContext it }
        try {
            fetch(spot).also {
                cachedFor = cacheKey
                cachedAt = now
                cached = it
            }
        } catch (e: Exception) {
            Log.w(TAG, "Could not fetch the weather: ${e.message}")
            null
        }
    }

    private fun geocode(city: String): Spot {
        val found = JSONArray(get("geo/1.0/direct", "q=${URLEncoder.encode(city, "UTF-8")}&limit=1"))
        require(found.length() > 0) { "unknown city" }
        val hit = found.getJSONObject(0)
        return Spot(hit.optString("name", city), hit.getDouble("lat"), hit.getDouble("lon"))
    }

    private fun fetch(spot: Spot): WeatherReport {
        val position = "lat=${spot.latitude}&lon=${spot.longitude}&units=metric"
        val current = JSONObject(get("data/2.5/weather", position))
        val forecast = JSONObject(get("data/2.5/forecast", position))
        val steps = forecast.getJSONArray("list").objects()
        val timezone = forecast.optJSONObject("city")?.optInt("timezone", 0) ?: 0

        val place = spot.name.ifBlank { current.optString("name") }.ifBlank { forecast.optJSONObject("city")?.optString("name").orEmpty() }
        val firstChance = steps.firstOrNull()?.let(::chanceOf) ?: 0
        return WeatherReport(
            place = place,
            latitude = spot.latitude,
            longitude = spot.longitude,
            current = point(current, firstChance),
            hourly = steps.take(HOURLY_STEPS).map { point(it, chanceOf(it)) },
            daily = daily(steps, timezone),
        )
    }

    private fun point(json: JSONObject, chance: Int): WeatherPoint {
        val main = json.getJSONObject("main")
        val wind = json.optJSONObject("wind")
        val temperature = main.getDouble("temp")
        val humidity = main.optInt("humidity", 0)
        return WeatherPoint(
            time = json.getLong("dt"),
            temperature = temperature.roundToInt(),
            feelsLike = main.optDouble("feels_like", temperature).roundToInt(),
            condition = condition(json.getJSONArray("weather").getJSONObject(0).getInt("id")),
            windDirection = wind?.optInt("deg", 0) ?: 0,
            windSpeed = wind?.optDouble("speed", 0.0) ?: 0.0,
            precipitationChance = chance,
            humidity = humidity,
            dewPoint = dewPoint(temperature, humidity),
        )
    }

    private fun daily(steps: List<JSONObject>, timezone: Int): List<DailyWeather> =
        steps.groupBy { (it.getLong("dt") + timezone) / SECONDS_PER_DAY }.entries.take(DAYS).map { (day, entries) ->
            // The entry nearest midday describes the day best.
            val noon = entries.minBy { abs(((it.getLong("dt") + timezone) % SECONDS_PER_DAY) - SECONDS_PER_DAY / 2) }
            DailyWeather(
                time = day * SECONDS_PER_DAY - timezone + SECONDS_PER_DAY / 2,
                // Day 0 of the Unix calendar was a Thursday; the watch counts Sunday as 0.
                dayOfWeek = ((day + THURSDAY) % DAYS_PER_WEEK).toInt(),
                high = entries.maxOf { it.getJSONObject("main").getDouble("temp_max") }.roundToInt(),
                low = entries.minOf { it.getJSONObject("main").getDouble("temp_min") }.roundToInt(),
                condition = condition(noon.getJSONArray("weather").getJSONObject(0).getInt("id")),
                precipitationChance = entries.maxOf(::chanceOf),
            )
        }

    private fun chanceOf(json: JSONObject): Int = (json.optDouble("pop", 0.0) * 100).roundToInt()

    /** Dew point from temperature and humidity (Magnus formula). */
    private fun dewPoint(celsius: Double, humidity: Int): Int {
        if (humidity <= 0) return celsius.roundToInt()
        val g = ln(humidity / 100.0) + MAGNUS_A * celsius / (MAGNUS_B + celsius)
        return (MAGNUS_B * g / (MAGNUS_A - g)).roundToInt()
    }

    /** OpenWeather's condition ids on the watch's weather status codes. */
    private fun condition(id: Int): Int = when (id) {
        800 -> 0
        801, 802 -> 1
        803 -> 2
        804 -> 22
        in 200..232 -> 6
        in 300..321 -> 16
        500 -> 16
        501 -> 3
        in 502..504, 522, 531 -> 17
        511 -> 7
        520, 521 -> 13
        600 -> 18
        601 -> 4
        602 -> 19
        611, 612, 613, 615, 616 -> 20
        620, 621, 622 -> 4
        721 -> 11
        771, 781 -> 5
        in 701..762 -> 8
        else -> 15
    }

    private fun get(path: String, query: String): String {
        val connection = URL("https://api.openweathermap.org/$path?$query&appid=$key").openConnection() as HttpURLConnection
        connection.connectTimeout = TIMEOUT_MS
        connection.readTimeout = TIMEOUT_MS
        try {
            // The address carries the key, so only the status is ever reported, never the address.
            check(connection.responseCode == HttpURLConnection.HTTP_OK) { "OpenWeather answered ${connection.responseCode}" }
            return connection.inputStream.bufferedReader().use { it.readText() }
        } finally {
            connection.disconnect()
        }
    }

    private fun JSONArray.objects(): List<JSONObject> = (0 until length()).map { getJSONObject(it) }

    private companion object {
        const val TAG = "PulseWatch"
        const val CACHE_MS = 10 * 60 * 1000L
        const val TIMEOUT_MS = 10_000
        const val HOURLY_STEPS = 8
        const val DAYS = 5
        const val DAYS_PER_WEEK = 7
        const val SECONDS_PER_DAY = 86_400L
        const val THURSDAY = 4
        const val MAGNUS_A = 17.62
        const val MAGNUS_B = 243.12
    }
}
