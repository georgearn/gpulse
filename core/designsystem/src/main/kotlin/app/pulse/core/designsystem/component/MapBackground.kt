package app.pulse.core.designsystem.component

import android.content.Context
import android.graphics.BitmapFactory
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import app.pulse.core.model.GeoPoint
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.security.MessageDigest
import java.util.Locale

/**
 * The map behind a run's route. Like the original app it uses Mapbox maps; here the route is drawn on the map by
 * Mapbox's static image service, which needs no SDK. The image is kept on the phone, so a run's map is fetched once.
 * The route's coordinates are part of the request to Mapbox, so only a run the user opens is ever sent.
 */
internal object MapBackground {
    private const val WIDTH = 640
    private const val HEIGHT = 420
    private const val MAX_POINTS = 250
    private const val TIMEOUT_MS = 10_000
    private const val PADDING = 40
    private const val LINE = "path-5+ff5a1f-1"

    suspend fun load(context: Context, token: String, route: List<GeoPoint>, dark: Boolean): ImageBitmap? = withContext(Dispatchers.IO) {
        if (token.isBlank() || route.size < 2) return@withContext null
        val style = if (dark) "dark-v11" else "outdoors-v12"
        val sampled = sample(route)
        val start = route.first()
        val end = route.last()
        val overlay = listOf(
            "pin-s-a+2e7d32(${coordinate(start)})",
            "pin-s-b+212121(${coordinate(end)})",
            "$LINE(${URLEncoder.encode(encode(sampled), "UTF-8")})",
        ).joinToString(",")
        val address = "https://api.mapbox.com/styles/v1/mapbox/$style/static/$overlay/auto/${WIDTH}x$HEIGHT@2x?padding=$PADDING&access_token=$token"
        val cache = File(File(context.cacheDir, "maps").apply { mkdirs() }, "${digest("$style|$overlay")}.png")
        if (!cache.exists()) {
            val bytes = download(address) ?: return@withContext null
            cache.writeBytes(bytes)
        }
        BitmapFactory.decodeFile(cache.path)?.asImageBitmap()
    }

    private fun download(address: String): ByteArray? = try {
        val connection = URL(address).openConnection() as HttpURLConnection
        connection.connectTimeout = TIMEOUT_MS
        connection.readTimeout = TIMEOUT_MS
        try {
            if (connection.responseCode == HttpURLConnection.HTTP_OK) connection.inputStream.use { it.readBytes() } else null
        } finally {
            connection.disconnect()
        }
    } catch (e: java.io.IOException) {
        null
    }

    private fun coordinate(point: GeoPoint): String = String.format(Locale.US, "%.6f,%.6f", point.longitude, point.latitude)

    private fun digest(text: String): String =
        MessageDigest.getInstance("SHA-1").digest(text.toByteArray()).joinToString("") { "%02x".format(it) }

    /** At most [MAX_POINTS] points, evenly spaced, always keeping the last one, so the request stays short. */
    private fun sample(route: List<GeoPoint>): List<GeoPoint> {
        if (route.size <= MAX_POINTS) return route
        val step = route.size.toDouble() / MAX_POINTS
        return (0 until MAX_POINTS).map { route[(it * step).toInt()] } + route.last()
    }

    /** Google's encoded polyline format with five decimals, which the static image service reads. */
    private fun encode(points: List<GeoPoint>): String {
        val out = StringBuilder()
        var lastLat = 0
        var lastLon = 0
        for (point in points) {
            val lat = Math.round(point.latitude * 1e5).toInt()
            val lon = Math.round(point.longitude * 1e5).toInt()
            put(lat - lastLat, out)
            put(lon - lastLon, out)
            lastLat = lat
            lastLon = lon
        }
        return out.toString()
    }

    private fun put(delta: Int, out: StringBuilder) {
        var value = if (delta < 0) (delta shl 1).inv() else delta shl 1
        while (value >= 0x20) {
            out.append(((0x20 or (value and 0x1f)) + 63).toChar())
            value = value shr 5
        }
        out.append((value + 63).toChar())
    }
}
