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
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

@Serializable
internal data class ManualWorkoutRecord(
    val id: String,
    val type: String,
    val startedAtIso: String,
    val durationSeconds: Int,
    val distanceMeters: Int?,
    val averageHeartRate: Int?,
    val effort: Int,
    val notes: String,
)

@Singleton
internal class ManualWorkoutStore @Inject constructor(
    @ApplicationContext context: Context,
) {
    private val file = File(context.filesDir, FILE_NAME)
    private val mutex = Mutex()
    private val state = MutableStateFlow(readFromDisk())
    val records: StateFlow<List<ManualWorkoutRecord>> = state.asStateFlow()

    suspend fun add(record: ManualWorkoutRecord) = mutate { it + record }

    suspend fun replaceAll(records: List<ManualWorkoutRecord>) = mutate { records }

    private suspend fun mutate(transform: (List<ManualWorkoutRecord>) -> List<ManualWorkoutRecord>) {
        mutex.withLock {
            val next = transform(state.value)
            withContext(Dispatchers.IO) { file.writeText(json.encodeToString(serializer, next)) }
            state.value = next
        }
    }

    private fun readFromDisk(): List<ManualWorkoutRecord> =
        runCatching { json.decodeFromString(serializer, file.readText()) }.getOrDefault(emptyList())

    companion object {
        private const val FILE_NAME = "manual_workouts.json"
        private val json = Json { ignoreUnknownKeys = true }
        private val serializer = ListSerializer(ManualWorkoutRecord.serializer())
    }
}
