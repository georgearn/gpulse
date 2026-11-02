package app.pulse.core.garmin

import java.net.HttpURLConnection
import java.net.URL

class HttpResponse(val status: Int, val body: ByteArray) {
    val ok: Boolean get() = status in 200..299
    val text: String get() = body.toString(Charsets.UTF_8)
}

/** One blocking HTTP call; swapped for a fake in tests. */
fun interface HttpTransport {
    fun call(method: String, url: String, headers: Map<String, String>): HttpResponse
}

class UrlConnectionTransport(private val timeoutMillis: Int = 30_000) : HttpTransport {
    override fun call(method: String, url: String, headers: Map<String, String>): HttpResponse {
        val connection = URL(url).openConnection() as HttpURLConnection
        try {
            connection.requestMethod = method
            connection.connectTimeout = timeoutMillis
            connection.readTimeout = timeoutMillis
            headers.forEach { (name, value) -> connection.setRequestProperty(name, value) }
            val status = connection.responseCode
            val stream = if (status in 200..299) connection.inputStream else connection.errorStream
            return HttpResponse(status, stream?.use { it.readBytes() } ?: ByteArray(0))
        } finally {
            connection.disconnect()
        }
    }
}
