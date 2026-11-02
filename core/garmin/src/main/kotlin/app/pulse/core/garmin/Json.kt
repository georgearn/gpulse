package app.pulse.core.garmin

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlin.math.roundToInt

fun JsonElement?.asObject(): JsonObject? = this as? JsonObject

fun JsonObject.sub(key: String): JsonObject? = this[key] as? JsonObject

fun JsonObject.list(key: String): List<JsonElement> = (this[key] as? JsonArray).orEmpty()

fun JsonObject.text(key: String): String? = (this[key] as? JsonPrimitive)?.takeUnless { it is JsonNull }?.contentOrNull

fun JsonObject.number(key: String): Double? = (this[key] as? JsonPrimitive)?.takeUnless { it is JsonNull }?.doubleOrNull

fun JsonObject.whole(key: String): Int? = number(key)?.takeIf { it.isFinite() }?.roundToInt()

fun JsonObject.long(key: String): Long? = number(key)?.takeIf { it.isFinite() }?.toLong()

fun JsonObject.flag(key: String): Boolean = (this[key] as? JsonPrimitive)?.contentOrNull == "true"
