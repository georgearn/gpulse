package app.pulse.core.garmin

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import java.time.LocalDate

/**
 * The Personal API endpoints the app reads. Each call returns Garmin's JSON untouched, so it can be stored as it came
 * and mapped when it is read; ranges longer than an endpoint accepts are split into several requests.
 */
class GarminApi(private val client: PersonalApiClient) {

    suspend fun verifyKey() = client.verifyKey()

    /** The `data` entries of the daily summaries between two days. */
    suspend fun dailySummaries(start: LocalDate, end: LocalDate): List<JsonObject> =
        windows(start, end, SUMMARIES_MAX_DAYS).flatMap { (from, to) ->
            client.get("/usersummary-service/v2/dailysummaries", mapOf("startDate" to from, "endDate" to to))
                .asObject()?.list("data").orEmpty().mapNotNull { it.asObject() }
        }

    suspend fun sleepSummaries(start: LocalDate, end: LocalDate): List<JsonObject> =
        windows(start, end, SLEEP_MAX_DAYS).flatMap { (from, to) ->
            client.get("/sleep-service/sleep/dailySleepSummariesByDate", mapOf("startDate" to from, "endDate" to to))
                .entries()
        }

    suspend fun hrvSummaries(start: LocalDate, end: LocalDate): List<JsonObject> =
        windows(start, end, HRV_MAX_DAYS).flatMap { (from, to) ->
            val element = client.get("/hrv-service/hrv/daily/$from/$to")
            element.asObject()?.list("hrvSummaries")?.mapNotNull { it.asObject() } ?: element.entries()
        }

    /** The raw weight range response; its measurements are read by [weightEntriesOf]. */
    suspend fun weightRange(start: LocalDate, end: LocalDate): List<JsonElement> =
        windows(start, end, WEIGHT_MAX_DAYS).mapNotNull { (from, to) ->
            client.get("/weight-service/weight/range/$from/$to", mapOf("includeAll" to "true"))
        }

    suspend fun foodLog(day: LocalDate): JsonElement? = client.get("/nutrition-service/food/logs/$day")

    /** One page of the activity list, newest first. */
    suspend fun activities(start: Int, limit: Int, from: LocalDate?, to: LocalDate?): List<JsonObject> =
        client.get(
            "/activitylist-service/activities/search/activities",
            mapOf("start" to start, "limit" to limit, "startDate" to from, "endDate" to to),
        ).entries()

    suspend fun activity(id: Long): JsonElement? = client.get("/activity-service/activity/$id")

    suspend fun fitnessAge(day: LocalDate): JsonElement? = client.get("/fitnessage-service/fitnessage/v2/$day")

    suspend fun heartRateZones(): JsonElement? = client.get("/biometric-service/heartRateZones/v2")

    suspend fun profileSettings(): JsonElement? = client.get("/userprofile-service/userprofile/settings")

    private fun JsonElement?.entries(): List<JsonObject> = (this as? JsonArray)?.mapNotNull { it.asObject() }.orEmpty()

    private fun windows(start: LocalDate, end: LocalDate, maxDays: Long): List<Pair<LocalDate, LocalDate>> {
        val result = ArrayList<Pair<LocalDate, LocalDate>>()
        var from = start
        while (!from.isAfter(end)) {
            val to = minOf(from.plusDays(maxDays - 1), end)
            result += from to to
            from = to.plusDays(1)
        }
        return result
    }

    private companion object {
        // Longest ranges the endpoints accept, as the official client's users have found them.
        const val SUMMARIES_MAX_DAYS = 365L
        const val SLEEP_MAX_DAYS = 31L
        const val HRV_MAX_DAYS = 31L
        const val WEIGHT_MAX_DAYS = 31L
    }
}
