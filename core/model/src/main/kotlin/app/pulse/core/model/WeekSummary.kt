package app.pulse.core.model

data class LoadBucket(val value: Int, val targetMin: Int, val targetMax: Int) {
    val status: LoadStatus
        get() = when {
            value < targetMin -> LoadStatus.Low
            value > targetMax -> LoadStatus.High
            else -> LoadStatus.OnTarget
        }
}

enum class LoadStatus { Low, OnTarget, High }

data class WeekSummary(
    val activeSeconds: Int,
    val load: Int,
    val workoutCount: Int,
    val loadByDay: List<Int>,
    val todayIndex: Int,
    val lowAerobic: LoadBucket,
    val highAerobic: LoadBucket,
    val anaerobic: LoadBucket,
)
