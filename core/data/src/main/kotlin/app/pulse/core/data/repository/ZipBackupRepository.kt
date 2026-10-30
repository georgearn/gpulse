package app.pulse.core.data.repository

import android.content.Context
import android.net.Uri
import app.pulse.core.data.library.FitLibrary
import app.pulse.core.model.HeroMode
import app.pulse.core.model.HomeMetric
import app.pulse.core.model.ColorPalette
import app.pulse.core.model.ThemeMode
import app.pulse.core.model.UnitSystem
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import org.json.JSONObject
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream
import javax.inject.Inject

internal class ZipBackupRepository @Inject constructor(
    @ApplicationContext private val context: Context,
    private val store: ManualWorkoutStore,
    private val importedStore: ImportedWorkoutStore,
    private val restingHeartRateStore: ImportedRestingHeartRateStore,
    private val fitnessStore: ImportedFitnessStore,
    private val stepsStore: ImportedStepsStore,
    private val floorsStore: ImportedFloorsStore,
    private val stressStore: ImportedStressStore,
    private val fitLibrary: FitLibrary,
    private val bodyLogStore: BodyLogStore,
    private val preferences: UserPreferencesRepository,
) : BackupRepository {

    private val json = Json { ignoreUnknownKeys = true }
    private val serializer = ListSerializer(ManualWorkoutRecord.serializer())

    override suspend fun exportTo(uri: String): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val prefs = preferences.preferences.first()
            val prefsJson = JSONObject()
                .put("themeMode", prefs.themeMode.name)
                .put("colorPalette", prefs.palette.name)
                .put("languageTag", prefs.languageTag)
                .put("unitSystem", prefs.unitSystem.name)
                .put("heroMode", prefs.heroMode.name)
                .put("homeMetrics", prefs.homeMetrics.joinToString(",") { it.name })
            val output = requireNotNull(context.contentResolver.openOutputStream(Uri.parse(uri))) { "Cannot write backup" }
            ZipOutputStream(output).use { zip ->
                zip.putNextEntry(ZipEntry(WORKOUTS_ENTRY))
                zip.write(json.encodeToString(serializer, store.records.value).toByteArray())
                zip.closeEntry()
                zip.putNextEntry(ZipEntry(IMPORTED_ENTRY))
                zip.write(ImportedWorkoutStore.json.encodeToString(ImportedWorkoutStore.serializer, importedStore.records.value).toByteArray())
                zip.closeEntry()
                zip.putNextEntry(ZipEntry(PREFERENCES_ENTRY))
                zip.write(prefsJson.toString().toByteArray())
                zip.closeEntry()
            }
        }
    }

    override suspend fun importFrom(uri: String): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val entries = mutableMapOf<String, String>()
            ZipInputStream(requireNotNull(context.contentResolver.openInputStream(Uri.parse(uri)))).use { zip ->
                var entry = zip.nextEntry
                while (entry != null) {
                    entries[entry.name] = zip.readBytes().decodeToString()
                    entry = zip.nextEntry
                }
            }
            val workouts = json.decodeFromString(serializer, requireNotNull(entries[WORKOUTS_ENTRY]) { "Not a Pulse backup" })
            store.replaceAll(workouts)
            entries[IMPORTED_ENTRY]?.let { importedStore.replaceAll(ImportedWorkoutStore.json.decodeFromString(ImportedWorkoutStore.serializer, it)) }
            entries[PREFERENCES_ENTRY]?.let { applyPreferences(JSONObject(it)) }
            Unit
        }
    }

    override suspend fun importGarminCsv(uri: String): Result<Int> = withContext(Dispatchers.IO) {
        runCatching {
            val bytes = requireNotNull(context.contentResolver.openInputStream(Uri.parse(uri))) { "Cannot read file" }
                .use { it.readBytes() }
            // A zip of activity files from a Garmin account export (each with its route and heart rate).
            if (bytes.size > ZIP_MAGIC.size && bytes.take(ZIP_MAGIC.size) == ZIP_MAGIC) return@runCatching importActivityArchive(bytes)
            val text = bytes.decodeToString()
            // One file may bundle several exports, each introduced by a "#### name" line.
            val markers = SECTION_MARKER.findAll(text).toList()
            val sections = if (markers.isEmpty()) {
                listOf("" to text)
            } else {
                markers.mapIndexed { index, marker ->
                    val end = markers.getOrNull(index + 1)?.range?.first ?: text.length
                    marker.value.removePrefix("#### ").trim() to text.substring(marker.range.last + 1, end).trim('\r', '\n')
                }
            }.filter { it.second.isNotBlank() }
            val total = sections.sumOf { (name, body) -> importSection(name, body) }
            require(total > 0) { "Nothing recognised in this file" }
            total
        }
    }

    private fun importActivityArchive(bytes: ByteArray): Int {
        val files = LinkedHashMap<String, ByteArray>()
        ZipInputStream(bytes.inputStream()).use { zip ->
            var entry = zip.nextEntry
            while (entry != null) {
                if (!entry.isDirectory && entry.name.endsWith(".fit", ignoreCase = true)) files[entry.name] = zip.readBytes()
                entry = zip.nextEntry
            }
        }
        val added = fitLibrary.importActivities(files)
        require(added > 0) { "No new activities in this file" }
        return added
    }

    /** Detects which Garmin export a section is and stores it; returns the number of rows kept (0 if unrecognised). */
    private suspend fun importSection(name: String, text: String): Int = when {
        name == SECTION_STEPS -> GarminCsvParser.parseSteps(text).let { series ->
            if (series.points.isNotEmpty()) stepsStore.replace(series)
            series.points.size
        }
        name == SECTION_WEIGHT -> GarminWeightParser.parse(text).let { entries ->
            if (entries.isNotEmpty()) bodyLogStore.addWeights(entries)
            entries.size
        }
        name == SECTION_STRESS -> GarminCsvParser.parseSteps(text).let { series ->
            // Daily averages only; the export marks days with no reading as -1, which parseSteps skips.
            val days = series.points.filter { it.value in 1..100 }
            if (days.isNotEmpty()) stressStore.replace(StepsSeries(periodDays = 1, points = days))
            days.size
        }
        name == SECTION_FLOORS -> GarminCsvParser.parseSteps(text, goalColumn = FLOORS_GOAL_COLUMN).let { series ->
            if (series.points.isNotEmpty()) floorsStore.replace(series)
            series.points.size
        }
        GarminCsvParser.isVo2Max(text) -> GarminCsvParser.parseVo2Max(text)?.let { value ->
            fitnessStore.update { it.copy(vo2Max = value) }
            1
        } ?: 0
        GarminCsvParser.isFitnessAge(text) -> GarminCsvParser.parseFitnessAge(text).let { points ->
            if (points.isNotEmpty()) fitnessStore.update { it.copy(fitnessAge = points) }
            points.size
        }
        GarminCsvParser.isRestingHeartRate(text) -> GarminCsvParser.parseRestingHeartRate(text).let { points ->
            if (points.isNotEmpty()) restingHeartRateStore.addAll(points)
            points.size
        }
        else -> GarminCsvParser.parse(text).let { workouts ->
            if (workouts.isNotEmpty()) importedStore.addNew(workouts)
            workouts.size
        }
    }

    private suspend fun applyPreferences(data: JSONObject) {
        ThemeMode.entries.firstOrNull { it.name == data.optString("themeMode") }?.let { preferences.setThemeMode(it) }
        val palette = ColorPalette.entries.firstOrNull { it.name == data.optString("colorPalette") }
            ?: if (data.optBoolean("dynamicColor")) ColorPalette.MaterialYou else ColorPalette.GConnect
        preferences.setPalette(palette)
        preferences.setLanguageTag(data.optString("languageTag"))
        UnitSystem.entries.firstOrNull { it.name == data.optString("unitSystem") }?.let { preferences.setUnitSystem(it) }
        HeroMode.entries.firstOrNull { it.name == data.optString("heroMode") }?.let { preferences.setHeroMode(it) }
        val metrics = data.optString("homeMetrics").split(",").mapNotNull { name -> HomeMetric.entries.firstOrNull { it.name == name } }
        if (metrics.isNotEmpty()) preferences.setHomeMetrics(metrics)
    }

    private companion object {
        const val WORKOUTS_ENTRY = "manual_workouts.json"
        const val IMPORTED_ENTRY = "imported_workouts.json"
        const val PREFERENCES_ENTRY = "preferences.json"
        val SECTION_MARKER = Regex("(?m)^#### .*$")
        val ZIP_MAGIC = listOf<Byte>(0x50, 0x4B)
        const val SECTION_STEPS = "steps"
        const val SECTION_FLOORS = "floors"
        const val SECTION_STRESS = "stress"
        const val SECTION_WEIGHT = "weight"
        const val FLOORS_GOAL_COLUMN = 3
    }
}
