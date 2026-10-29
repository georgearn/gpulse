package app.pulse.core.model

enum class MetricSource { Watch, App }

enum class MetricGroup { Activity, Body, Fitness }

enum class HomeMetric(val group: MetricGroup, val source: MetricSource) {
    Steps(MetricGroup.Activity, MetricSource.Watch),
    Distance(MetricGroup.Activity, MetricSource.Watch),
    Floors(MetricGroup.Activity, MetricSource.Watch),
    Calories(MetricGroup.Activity, MetricSource.Watch),
    RestingHeartRate(MetricGroup.Body, MetricSource.Watch),
    HeartRate(MetricGroup.Body, MetricSource.Watch),
    Stress(MetricGroup.Body, MetricSource.Watch),
    BodyBattery(MetricGroup.Body, MetricSource.Watch),
    FitnessAge(MetricGroup.Fitness, MetricSource.App),
    Respiration(MetricGroup.Body, MetricSource.Watch),
    PulseOx(MetricGroup.Body, MetricSource.Watch),
    Weight(MetricGroup.Body, MetricSource.App),
    Hydration(MetricGroup.Body, MetricSource.App),
    Vo2Max(MetricGroup.Fitness, MetricSource.App),
    IntensityMinutes(MetricGroup.Activity, MetricSource.Watch),
    ;

    companion object {
        val defaults: List<HomeMetric> = listOf(Steps, RestingHeartRate, BodyBattery, FitnessAge)
    }
}
