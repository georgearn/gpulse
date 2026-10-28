package app.pulse.core.data.repository

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import app.pulse.core.model.SuggestedWorkout
import app.pulse.core.model.WatchFile
import app.pulse.core.model.WatchFileKind
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.withContext
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
internal class OutboxWatchFilesRepository @Inject constructor(
    @ApplicationContext private val context: Context,
) : WatchFilesRepository {

    private val directory = File(context.filesDir, OUTBOX_DIR).apply { mkdirs() }
    private val files = MutableStateFlow(scan())

    override val suggestions = listOf(
        SuggestedWorkout("strides", "Strides after easy run", "30 min easy + 6 x 20 s fast"),
        SuggestedWorkout("short-intervals", "Short intervals 8 x 1 min", "45 min, hard efforts with 2 min rest"),
        SuggestedWorkout("tempo", "Tempo 2 x 10 min", "50 min, at your lactate threshold"),
    )

    override fun observeFiles(): Flow<List<WatchFile>> = files

    override suspend fun importFile(uri: String): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val source = Uri.parse(uri)
            val name = displayName(source) ?: "file-" + System.currentTimeMillis()
            val target = uniqueFile(name)
            requireNotNull(context.contentResolver.openInputStream(source)) { "Cannot open $uri" }.use { input ->
                target.outputStream().use { output -> input.copyTo(output) }
            }
            files.value = scan()
        }
    }

    override suspend fun sendSuggestion(id: String) = withContext(Dispatchers.IO) {
        val suggestion = suggestions.firstOrNull { it.id == id } ?: return@withContext
        uniqueFile("workout-" + suggestion.id + ".json").writeText(
            "{\"title\":\"" + suggestion.title + "\",\"description\":\"" + suggestion.description + "\"}",
        )
        files.value = scan()
    }

    override suspend fun remove(id: String) = withContext(Dispatchers.IO) {
        File(directory, id).delete()
        files.value = scan()
        Unit
    }

    private fun scan(): List<WatchFile> = directory.listFiles().orEmpty()
        .sortedByDescending { it.lastModified() }
        .map { file ->
            val extension = file.extension.lowercase()
            WatchFile(
                id = file.name,
                name = file.nameWithoutExtension,
                kind = if (extension == "gpx") WatchFileKind.Course else WatchFileKind.Workout,
                format = extension.uppercase(),
                sizeBytes = file.length(),
            )
        }

    private fun uniqueFile(name: String): File {
        val base = File(name).nameWithoutExtension
        val extension = File(name).extension.let { if (it.isEmpty()) "" else ".$it" }
        var candidate = File(directory, base + extension)
        var counter = 1
        while (candidate.exists()) candidate = File(directory, "$base-${counter++}$extension")
        return candidate
    }

    private fun displayName(uri: Uri): String? =
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) cursor.getString(0) else null
        }

    private companion object {
        const val OUTBOX_DIR = "watch_outbox"
    }
}
