package app.pulse.navigation

import app.pulse.core.model.HomeMetric
import app.pulse.core.model.TrendMetric

internal fun HomeMetric.toTrendMetric(): TrendMetric? = when (this) {
    HomeMetric.Steps -> TrendMetric.Steps
    HomeMetric.Floors -> TrendMetric.Floors
    HomeMetric.RestingHeartRate, HomeMetric.HeartRate -> TrendMetric.HeartRate
    HomeMetric.Stress -> TrendMetric.Stress
    HomeMetric.BodyBattery -> TrendMetric.BodyBattery
    HomeMetric.Distance -> TrendMetric.Distance
    HomeMetric.Calories -> TrendMetric.Calories
    HomeMetric.IntensityMinutes -> TrendMetric.Intensity
    HomeMetric.Respiration -> TrendMetric.Respiration
    HomeMetric.PulseOx -> TrendMetric.PulseOx
    HomeMetric.Weight -> TrendMetric.Weight
    HomeMetric.Hydration -> TrendMetric.Hydration
    HomeMetric.Vo2Max -> TrendMetric.Vo2Max
    HomeMetric.FitnessAge -> null
}
