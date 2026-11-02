package app.pulse.core.data.store

import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

/** Garmin's responses as they came, one file per data set. Reading maps them again, so a parser fix needs no new download. */
@Singleton
class GarminCache @Inject constructor(@ApplicationContext context: Context) {
    private val directory = File(context.filesDir, "garmin").apply { mkdirs() }

    @Synchronized
    fun read(name: String): JsonElement? =
        File(directory, name).takeIf { it.exists() }?.let { runCatching { Json.parseToJsonElement(it.readText()) }.getOrNull() }

    @Synchronized
    fun write(name: String, element: JsonElement) {
        val target = File(directory, name)
        val temporary = File(directory, "$name.tmp")
        temporary.writeText(element.toString())
        if (!temporary.renameTo(target)) {
            target.delete()
            temporary.renameTo(target)
        }
    }

    @Synchronized
    fun clear() {
        directory.listFiles()?.forEach { it.delete() }
    }
}
