package app.pulse.core.garmin

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.util.Base64

class TokenTest {
    private val now = 1_000_000L

    private fun jwt(expiry: Long): String {
        val encoder = Base64.getUrlEncoder().withoutPadding()
        return "${encoder.encodeToString("{}".toByteArray())}.${encoder.encodeToString("""{"exp":$expiry}""".toByteArray())}.sig"
    }

    private class Fake(val replies: (String, String) -> HttpResponse) : HttpTransport {
        val calls = ArrayList<String>()
        override fun call(method: String, url: String, headers: Map<String, String>): HttpResponse {
            calls += "$method ${url.substringAfter("garmin.com")}"
            return replies(method, url)
        }
    }

    @Test
    fun tokenIsExchangedOnceAndReused() {
        val transport = Fake { method, _ -> if (method == "POST") HttpResponse(200, jwt(now + 86_400).toByteArray()) else HttpResponse(200, "[]".toByteArray()) }
        val client = PersonalApiClient({ "key" }, transport, nowSeconds = { now })
        runBlocking { client.get("/a"); client.get("/b") }
        assertEquals(1, transport.calls.count { it.startsWith("POST") })
    }

    @Test
    fun a401GetsOneFreshToken() {
        var first = true
        val transport = Fake { method, _ ->
            when {
                method == "POST" -> HttpResponse(200, jwt(now + 86_400).toByteArray())
                first -> { first = false; HttpResponse(401, ByteArray(0)) }
                else -> HttpResponse(200, "{}".toByteArray())
            }
        }
        val client = PersonalApiClient({ "key" }, transport, nowSeconds = { now })
        runBlocking { client.get("/a") }
        assertEquals(2, transport.calls.count { it.startsWith("POST") })
    }

    @Test
    fun rejectedKeyIsReportedAsSuch() {
        val client = PersonalApiClient({ "key" }, Fake { _, _ -> HttpResponse(403, ByteArray(0)) }, nowSeconds = { now })
        try {
            runBlocking { client.verifyKey() }
            fail()
        } catch (expected: ApiKeyRejectedException) {
            assertEquals(403, expected.status)
        }
    }

    @Test
    fun missingKeyIsRejected() {
        val client = PersonalApiClient({ null }, Fake { _, _ -> HttpResponse(200, ByteArray(0)) })
        try {
            runBlocking { client.get("/a") }
            fail()
        } catch (expected: ApiKeyRejectedException) {
            assertTrue(expected.message!!.contains("rejected"))
        }
    }

    @Test
    fun emptyAndNullBodiesGiveNull() {
        val client = PersonalApiClient({ "key" }, Fake { method, _ -> if (method == "POST") HttpResponse(200, jwt(now + 86_400).toByteArray()) else HttpResponse(200, "null".toByteArray()) }, nowSeconds = { now })
        assertEquals(null, runBlocking { client.get("/a") })
    }
}
