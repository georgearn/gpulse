package app.pulse.core.data.repository

import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.MapSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

/** One workout as the user changed it. [deleted] hides the workout (the watch's file stays on the phone). */
@Serializable
internal data class WorkoutEditRecord(
    val title: String = "",
    val type: String = "Other",
    val startedAtIso: String = "",
    val durationSeconds: Int = 0,
    val distanceMeters: Int? = null,
    val calories: Int? = null,
    val note: String = "",
    val deleted: Boolean = false,
)

/** The changes made to workouts, kept by workout id so they survive a new sync of the same file. */
@Singleton
internal class WorkoutEditStore @Inject constructor(
    @ApplicationContext context: Context,
) {
    private val file = File(context.filesDir, FILE_NAME)
    private val mutex = Mutex()
    private val state = MutableStateFlow(readFromDisk())
    val edits: StateFlow<Map<String, WorkoutEditRecord>> = state.asStateFlow()

    suspend fun put(id: String, record: WorkoutEditRecord) = mutex.withLock { write(state.value + (id to record)) }

    suspend fun remove(id: String) = mutex.withLock { write(state.value - id) }

    private suspend fun write(next: Map<String, WorkoutEditRecord>) {
        withContext(Dispatchers.IO) { file.writeText(json.encodeToString(serializer, next)) }
        state.value = next
    }

    private fun readFromDisk(): Map<String, WorkoutEditRecord> =
        runCatching { json.decodeFromString(serializer, file.readText()) }.getOrDefault(emptyMap())

    private companion object {
        const val FILE_NAME = "workout_edits.json"
        val json = Json { ignoreUnknownKeys = true }
        val serializer = MapSerializer(String.serializer(), WorkoutEditRecord.serializer())
    }
}
