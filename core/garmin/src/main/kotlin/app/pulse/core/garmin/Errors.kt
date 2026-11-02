package app.pulse.core.garmin

/** The Personal API answered with an error status. */
open class GarminApiException(val status: Int, val path: String, message: String) : RuntimeException(message)

/** Garmin refused the API key itself: it expired, was deleted, or was mistyped. A new key is the only fix. */
class ApiKeyRejectedException(status: Int) :
    GarminApiException(status, TOKEN_PATH, "Garmin rejected the Personal API key (HTTP $status)")
