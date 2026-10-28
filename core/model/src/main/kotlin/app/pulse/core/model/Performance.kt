package app.pulse.core.model

enum class TrainingStatus { Productive, Maintaining, Recovery, Unproductive, Overreaching }

data class FitnessAgeFactor(val kind: FitnessAgeFactorKind, val value: Double, val score: Float)

enum class FitnessAgeFactorKind { Vo2Max, RestingHeartRate, BodyMassIndex, HardMinutes }

data class LactateThreshold(
    val heartRate: Int,
    val percentOfMaxHeartRate: Int,
    val paceSecondsPerKm: Int,
    val paceHistory: List<Int>,
    val secondsFasterThanBefore: Int,
)

data class RacePrediction(val distance: RaceDistance, val seconds: Int, val changeSeconds: Int)

enum class RaceDistance { FiveK, TenK, HalfMarathon, Marathon }

data class Vo2Max(val value: Int, val history: List<Float>)

data class PerformanceSnapshot(
    val trainingStatus: TrainingStatus,
    val readiness: Int,
    val hrvMilliseconds: Int,
    val weeklyLoad: Int,
    val fitnessAge: Int,
    val actualAge: Int,
    val fitnessAgeFactors: List<FitnessAgeFactor>,
    val lactateThreshold: LactateThreshold,
    val vo2Max: Vo2Max,
    val racePredictions: List<RacePrediction>,
)
