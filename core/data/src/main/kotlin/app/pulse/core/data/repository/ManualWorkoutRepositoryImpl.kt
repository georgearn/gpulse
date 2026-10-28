package app.pulse.core.data.repository

import app.pulse.core.model.ManualWorkoutInput
import java.util.UUID
import javax.inject.Inject

internal class ManualWorkoutRepositoryImpl @Inject constructor(
    private val store: ManualWorkoutStore,
) : ManualWorkoutRepository {
    override suspend fun log(input: ManualWorkoutInput) {
        store.add(
            ManualWorkoutRecord(
                id = "m-" + UUID.randomUUID(),
                type = input.type.name,
                startedAtIso = input.startedAt.toString(),
                durationSeconds = input.durationSeconds,
                distanceMeters = input.distanceMeters,
                averageHeartRate = input.averageHeartRate,
                effort = input.effort,
                notes = input.notes,
            ),
        )
    }
}
