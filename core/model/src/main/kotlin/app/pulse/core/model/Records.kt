package app.pulse.core.model

import java.time.LocalDate

enum class RecordSport { Running, Cycling, Strength, Walking }

enum class RecordKind {
    Fastest1K, FastestMile, Fastest5K, Fastest10K, FastestHalf, FastestMarathon,
    LongestRun, MostAscent, MostStepsDay, MostStepsWeek, MostFloorsDay,
    LongestRide, FastestAverageSpeed, HeaviestLift, MostRepsSession,
}

data class PersonalRecord(
    val kind: RecordKind,
    val sport: RecordSport,
    val seconds: Int? = null,
    val meters: Int? = null,
    val count: Int? = null,
    val date: LocalDate? = null,
    val isNew: Boolean = false,
)
