package app.pulse.core.data.store

import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class GarminCacheTest {
    @get:Rule
    val folder = TemporaryFolder()

    private fun cache() = GarminCache(folder.newFolder())

    private fun zipOf(vararg entries: Pair<String, String>): ByteArray {
        val out = ByteArrayOutputStream()
        ZipOutputStream(out).use { zip ->
            entries.forEach { (name, text) ->
                zip.putNextEntry(ZipEntry(name))
                zip.write(text.toByteArray())
                zip.closeEntry()
            }
        }
        return out.toByteArray()
    }

    @Test
    fun exportThenImportRestoresTheFiles() {
        val source = cache()
        source.write("days.json", Json.parseToJsonElement("""{"2026-10-28":{"steps":9324}}"""))
        source.write("weight.json", Json.parseToJsonElement("""{"1":{"weight":91400}}"""))
        val bytes = ByteArrayOutputStream().also { source.exportTo(it) }.toByteArray()

        val target = cache()
        target.write("old.json", Json.parseToJsonElement("{}"))
        assertTrue(target.importFrom(ByteArrayInputStream(bytes)))
        assertEquals(source.read("days.json"), target.read("days.json"))
        assertEquals(source.read("weight.json"), target.read("weight.json"))
        assertNull(target.read("old.json"))
    }

    @Test
    fun aZipWithoutTheManifestIsRefusedAndNothingChanges() {
        val target = cache()
        target.write("days.json", Json.parseToJsonElement("""{"a":1}"""))
        assertFalse(target.importFrom(ByteArrayInputStream(zipOf("days.json" to "{}"))))
        assertEquals(Json.parseToJsonElement("""{"a":1}"""), target.read("days.json"))
    }

    @Test
    fun entryNamesThatEscapeTheFolderAreRefused() {
        val target = cache()
        val evil = zipOf("manifest.json" to """{"app":"pulse"}""", "../evil.json" to "{}")
        assertFalse(target.importFrom(ByteArrayInputStream(evil)))
    }

    @Test
    fun aFileThatIsNotJsonIsRefused() {
        val target = cache()
        val broken = zipOf("manifest.json" to """{"app":"pulse"}""", "days.json" to "not json")
        assertFalse(target.importFrom(ByteArrayInputStream(broken)))
    }

    @Test
    fun aFileThatIsNotAZipIsRefused() {
        assertFalse(cache().importFrom(ByteArrayInputStream("plain text".toByteArray())))
    }
}
