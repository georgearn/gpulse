package app.pulse.core.data.store

import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import java.io.File
import java.io.InputStream
import java.io.OutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream
import javax.inject.Inject
import javax.inject.Singleton

/** Garmin's responses as they came, one file per data set. Reading maps them again, so a parser fix needs no new download. */
@Singleton
class GarminCache internal constructor(private val directory: File) {
    @Inject
    constructor(@ApplicationContext context: Context) : this(File(context.filesDir, "garmin").apply { mkdirs() })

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

    /** Writes every stored file into a zip, with a small manifest naming the app and the day it was saved. */
    @Synchronized
    fun exportTo(out: OutputStream) {
        ZipOutputStream(out).use { zip ->
            directory.listFiles().orEmpty().filter { it.isFile && SAFE_NAME.matches(it.name) }.sortedBy { it.name }.forEach { file ->
                zip.putNextEntry(ZipEntry(file.name))
                file.inputStream().use { it.copyTo(zip) }
                zip.closeEntry()
            }
            zip.putNextEntry(ZipEntry(MANIFEST))
            zip.write("""{"app":"pulse","savedAt":${System.currentTimeMillis()}}""".toByteArray())
            zip.closeEntry()
        }
    }

    /**
     * Replaces the stored files with those of a zip made by [exportTo]. A zip without the manifest, or with an entry
     * whose name is not a plain file name, is refused and nothing is changed. Returns whether it was accepted.
     */
    @Synchronized
    fun importFrom(input: InputStream): Boolean {
        val entries = LinkedHashMap<String, ByteArray>()
        ZipInputStream(input).use { zip ->
            while (true) {
                val entry = zip.nextEntry ?: break
                if (entry.isDirectory) continue
                if (!SAFE_NAME.matches(entry.name) || entries.size >= MAX_ENTRIES) return false
                entries[entry.name] = zip.readBytes()
            }
        }
        val manifest = entries[MANIFEST]?.toString(Charsets.UTF_8) ?: return false
        if (!manifest.contains("\"app\":\"pulse\"")) return false
        if (entries.any { (name, bytes) -> runCatching { Json.parseToJsonElement(bytes.toString(Charsets.UTF_8)) }.isFailure && name != MANIFEST }) return false
        directory.listFiles()?.forEach { it.delete() }
        entries.filterKeys { it != MANIFEST }.forEach { (name, bytes) -> File(directory, name).writeBytes(bytes) }
        return true
    }

    private companion object {
        const val MANIFEST = "manifest.json"
        const val MAX_ENTRIES = 2_000
        val SAFE_NAME = Regex("[A-Za-z0-9_.-]+\\.json")
    }
}
