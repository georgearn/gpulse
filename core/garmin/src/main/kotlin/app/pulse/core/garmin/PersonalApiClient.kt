package app.pulse.core.garmin

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import java.net.URLEncoder
import java.util.Base64

const val DEFAULT_BASE_URL = "https://personal.connectapi.garmin.com"
const val TOKEN_PATH = "/personalapitoken-service/personal-api/personal-api-key/token"

/** The bearer token Garmin hands out for an API key; it lives about a day and cannot be refreshed, only re-requested. */
class BearerToken(val value: String, val expiresAtSeconds: Long)

/** Where the app keeps the API key; it is read for every token exchange and never logged. */
fun interface ApiKeySource {
    fun apiKey(): String?
}

/**
 * Read-only client of Garmin's Personal API. A token is exchanged from the key when needed, reused until it is within an
 * hour of expiring, and replaced once if Garmin answers 401 (a token can be revoked before it expires).
 */
class PersonalApiClient(
    private val keySource: ApiKeySource,
    private val transport: HttpTransport = UrlConnectionTransport(),
    private val baseUrl: String = DEFAULT_BASE_URL,
    private val nowSeconds: () -> Long = { System.currentTimeMillis() / 1000 },
) {
    private val lock = Mutex()
    private var token: BearerToken? = null

    /** Fetches a path and returns its JSON, or null for an empty body or a JSON null. */
    suspend fun get(path: String, params: Map<String, Any?> = emptyMap()): JsonElement? {
        val url = baseUrl + path + query(params)
        var response = authorized(url, forceNewToken = false)
        if (response.status == 401) response = authorized(url, forceNewToken = true)
        if (!response.ok) throw GarminApiException(response.status, path, "GET $path failed with HTTP ${response.status}")
        if (response.body.isEmpty()) return null
        return Json.parseToJsonElement(response.text).takeUnless { it is JsonNull }
    }

    /** Checks the key by exchanging it; throws [ApiKeyRejectedException] when Garmin does not accept it. */
    suspend fun verifyKey() {
        lock.withLock { token = null }
        tokenFor(forceNew = true)
    }

    private suspend fun authorized(url: String, forceNewToken: Boolean): HttpResponse {
        val bearer = tokenFor(forceNewToken)
        return withContext(Dispatchers.IO) {
            transport.call("GET", url, mapOf("Accept" to "application/json", "Authorization" to "Bearer ${bearer.value}"))
        }
    }

    private suspend fun tokenFor(forceNew: Boolean): BearerToken = lock.withLock {
        val current = token
        if (!forceNew && current != null && current.expiresAtSeconds - nowSeconds() > REFRESH_WINDOW_SECONDS) return current
        val key = keySource.apiKey()?.trim().orEmpty()
        if (key.isEmpty()) throw ApiKeyRejectedException(NO_KEY_STATUS)
        val response = withContext(Dispatchers.IO) {
            transport.call("POST", baseUrl + TOKEN_PATH, mapOf("Accept" to "*/*", "Authorization" to "ApiKey $key"))
        }
        if (!response.ok) {
            if (response.status in KEY_REJECTED_STATUSES) throw ApiKeyRejectedException(response.status)
            throw GarminApiException(response.status, TOKEN_PATH, "Token exchange failed with HTTP ${response.status}")
        }
        val raw = response.text.trim()
        BearerToken(raw, jwtExpiry(raw)).also { token = it }
    }

    private fun query(params: Map<String, Any?>): String {
        val parts = params.entries.filter { it.value != null }.map { (name, value) ->
            "$name=" + URLEncoder.encode(value.toString(), Charsets.UTF_8.name())
        }
        return if (parts.isEmpty()) "" else "?" + parts.joinToString("&")
    }

    private companion object {
        const val REFRESH_WINDOW_SECONDS = 3_600L
        const val NO_KEY_STATUS = 0
        val KEY_REJECTED_STATUSES = setOf(400, 401, 403)
    }
}

/** The `exp` claim of a JWT, in seconds since 1970. Without a readable claim the token is treated as short lived. */
internal fun jwtExpiry(jwt: String): Long {
    val payload = jwt.split('.').getOrNull(1) ?: return 0
    return runCatching {
        val json = Json.parseToJsonElement(String(Base64.getUrlDecoder().decode(payload)))
        (json as kotlinx.serialization.json.JsonObject)["exp"]?.let { (it as kotlinx.serialization.json.JsonPrimitive).content.toLong() } ?: 0L
    }.getOrDefault(0L)
}
