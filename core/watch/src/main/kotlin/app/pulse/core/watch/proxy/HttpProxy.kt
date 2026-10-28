package app.pulse.core.watch.proxy

import android.util.Log
import app.pulse.core.watch.notify.DataTransfers
import app.pulse.core.watch.protocol.PbMessage
import app.pulse.core.watch.protocol.PbWriter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.URL

/**
 * The watch has no internet of its own, so it asks the phone to fetch web addresses for it (weather, GPS satellite
 * data, app library), the Connect IQ HTTP service of the Smart envelope. The phone makes the request exactly as the
 * watch wrote it, headers included, and hands the answer back, directly when small and through the data transfer
 * service when the watch asked for that. Only https addresses on garmin.com are relayed.
 */
internal class HttpProxy(private val transfers: DataTransfers) {

    fun isRequest(message: ByteArray): Boolean = rawRequest(message) != null

    /** The full protobuf answer for a request recognised by [isRequest]. */
    suspend fun handle(message: ByteArray): ByteArray = withContext(Dispatchers.IO) {
        val request = checkNotNull(rawRequest(message))
        val outcome = try {
            fetch(request)
        } catch (e: Exception) {
            Log.w(TAG, "Web request for the watch failed: ${e.javaClass.simpleName} ${e.message}")
            Outcome(STATUS_TIMED_OUT, 0, ByteArray(0), emptyList())
        }
        respond(request, outcome)
    }

    private class Outcome(val status: Int, val httpCode: Int, val body: ByteArray, val headers: List<Pair<String, String>>)

    private fun rawRequest(message: ByteArray): PbMessage? = PbMessage.parse(message).message(SERVICE)?.message(RAW_REQUEST)

    private fun fetch(request: PbMessage): Outcome {
        val address = request.string(URL_FIELD) ?: error("no url")
        val url = URL(address)
        require(url.protocol == "https" && (url.host == "garmin.com" || url.host.endsWith(".garmin.com"))) { "address not allowed" }
        val method = METHODS[request.int(METHOD_FIELD) ?: 1] ?: "GET"
        val connection = url.openConnection() as HttpURLConnection
        try {
            connection.requestMethod = method
            connection.connectTimeout = (request.int(CONNECT_TIMEOUT_FIELD)?.takeIf { it > 0 } ?: DEFAULT_TIMEOUT_S) * MILLIS
            connection.readTimeout = (request.int(READ_TIMEOUT_FIELD)?.takeIf { it > 0 } ?: DEFAULT_TIMEOUT_S) * MILLIS
            request.messages(HEADERS_FIELD).forEach { header ->
                val name = header.string(1)
                val value = header.string(2)
                if (name != null && value != null) connection.setRequestProperty(name, value)
            }
            val body = request.bytes(RAW_BODY_FIELD) ?: request.string(BODY_FIELD)?.toByteArray(Charsets.UTF_8)
            if (body != null && body.isNotEmpty() && method in BODY_METHODS) {
                connection.doOutput = true
                connection.outputStream.use { it.write(body) }
            }
            val code = connection.responseCode
            val stream = if (code >= HTTP_ERROR) connection.errorStream else connection.inputStream
            val data = stream?.use { it.readBytes() } ?: ByteArray(0)
            // Only the host and path are logged: the address and headers can carry the watch's access token.
            Log.d(
                TAG,
                "Web request for the watch: $method ${url.host}${url.path} -> $code, ${data.size} bytes " +
                    "(dataXfer=${request.bool(USE_DATA_XFER_FIELD)}, max=${request.int(MAX_SIZE_FIELD)}, type=${connection.contentType})",
            )
            // The watch decides how to read the body from these (gzip, JSON), so they go back as the server sent them.
            val headers = connection.headerFields.entries
                .filter { (name, _) -> name != null && name.lowercase() !in SKIPPED_HEADERS }
                .mapNotNull { (name, values) -> values.firstOrNull()?.let { name!! to it } }
            return Outcome(STATUS_OK, code, data, headers)
        } finally {
            connection.disconnect()
        }
    }

    private fun respond(request: PbMessage, outcome: Outcome): ByteArray {
        val maxSize = request.int(MAX_SIZE_FIELD) ?: 0
        val tooLarge = maxSize > 0 && outcome.body.size > maxSize
        val viaTransfer = request.bool(USE_DATA_XFER_FIELD) == true && outcome.body.isNotEmpty() && !tooLarge
        return PbWriter().message(SERVICE) {
            message(RAW_RESPONSE) {
                int(1, if (tooLarge) STATUS_TOO_LARGE else outcome.status)
                int(2, outcome.httpCode)
                if (!tooLarge && outcome.body.isNotEmpty()) {
                    if (viaTransfer) {
                        message(4) {
                            uint(1, transfers.register(outcome.body))
                            uint(2, outcome.body.size)
                        }
                    } else {
                        bytes(3, outcome.body)
                    }
                }
                outcome.headers.forEach { (name, value) ->
                    message(5) {
                        string(1, name)
                        string(2, value)
                    }
                }
            }
        }.toByteArray()
    }

    private companion object {
        const val TAG = "PulseWatch"

        // Smart envelope: the Connect IQ HTTP service, holding the raw resource request (5) and response (6).
        const val SERVICE = 2
        const val RAW_REQUEST = 5
        const val RAW_RESPONSE = 6

        const val URL_FIELD = 1
        const val MAX_SIZE_FIELD = 2
        const val METHOD_FIELD = 3
        const val BODY_FIELD = 4
        const val HEADERS_FIELD = 5
        const val USE_DATA_XFER_FIELD = 6
        const val RAW_BODY_FIELD = 7
        const val CONNECT_TIMEOUT_FIELD = 9
        const val READ_TIMEOUT_FIELD = 10

        // Headers about the connection, not the content, or cookies that mean nothing to the watch.
        val SKIPPED_HEADERS = setOf("transfer-encoding", "connection", "keep-alive", "set-cookie", "date", "server")
        const val STATUS_OK = 100
        const val STATUS_TIMED_OUT = 200
        const val STATUS_TOO_LARGE = 300
        const val HTTP_ERROR = 400
        const val DEFAULT_TIMEOUT_S = 20
        const val MILLIS = 1000
        val METHODS = mapOf(1 to "GET", 2 to "PUT", 3 to "POST", 4 to "DELETE", 5 to "PATCH", 6 to "HEAD")
        val BODY_METHODS = setOf("POST", "PUT", "PATCH")
    }
}
