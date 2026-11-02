package app.pulse.feature.training

import app.pulse.core.model.Activity
import app.pulse.core.model.SportGroup
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDateTime

class AssessmentTest {
    private fun run(
        cadence: Double? = null, contact: Double? = null, oscillation: Double? = null, ratio: Double? = null, effect: Double? = null,
        zones: List<Double> = emptyList(), speed: Double? = null, load: Double? = null, sport: SportGroup = SportGroup.Running,
    ) = Activity(
        id = 1, name = "", typeKey = "running", sport = sport, startedAt = LocalDateTime.of(2026, 10, 28, 18, 0), durationSeconds = 1800.0, movingSeconds = null,
        distanceMeters = 5000.0, averageSpeed = speed, maxSpeed = null, averageHeartRate = null, maxHeartRate = null, calories = null, steps = null, elevationGain = null,
        elevationLoss = null, averageCadence = cadence, maxCadence = null, averagePower = null, maxPower = null, normalizedPower = null, strideLengthCm = null,
        groundContactMs = contact, verticalOscillationCm = oscillation, verticalRatio = ratio, aerobicEffect = effect, anaerobicEffect = null, trainingEffectLabel = null,
        trainingLoad = load, bodyBatteryChange = null, lapCount = null, locationName = null, isPersonalRecord = false, isManual = false,
        heartRateZoneSeconds = zones, bestSplits = emptyList(), strokes = null,
    )

    private fun rating(kind: StatKind, activity: Activity, recent: List<Activity> = emptyList()) = assess(activity, recent).firstOrNull { it.kind == kind }?.rating

    @Test
    fun cadenceBands() {
        assertEquals(Rating.Good, rating(StatKind.Cadence, run(cadence = 174.0)))
        assertEquals(Rating.Ok, rating(StatKind.Cadence, run(cadence = 167.1)))
        assertEquals(Rating.Improve, rating(StatKind.Cadence, run(cadence = 152.0)))
    }

    @Test
    fun runningFormBandsFollowGarminsRanges() {
        assertEquals(Rating.Good, rating(StatKind.GroundContact, run(contact = 230.0)))
        assertEquals(Rating.Ok, rating(StatKind.GroundContact, run(contact = 261.9)))
        assertEquals(Rating.Improve, rating(StatKind.GroundContact, run(contact = 300.0)))
        assertEquals(Rating.Ok, rating(StatKind.VerticalOscillation, run(oscillation = 8.96)))
        assertEquals(Rating.Ok, rating(StatKind.VerticalRatio, run(ratio = 7.88)))
        assertEquals(Rating.Improve, rating(StatKind.VerticalRatio, run(ratio = 9.5)))
    }

    @Test
    fun formStatsAreOnlyForRuns() {
        assertNull(rating(StatKind.Cadence, run(cadence = 150.0, sport = SportGroup.Cycling)))
    }

    @Test
    fun trainingEffectBands() {
        assertEquals(Rating.Good, rating(StatKind.AerobicEffect, run(effect = 3.1)))
        assertEquals(Rating.Ok, rating(StatKind.AerobicEffect, run(effect = 2.4)))
        assertEquals(Rating.Info, rating(StatKind.AerobicEffect, run(effect = 1.2)))
    }

    @Test
    fun intensityMixNeedsAtLeastTenMinutes() {
        assertEquals(Rating.Good, rating(StatKind.IntensityMix, run(zones = listOf(300.0, 700.0, 200.0, 0.0, 0.0))))
        assertEquals(Rating.Ok, rating(StatKind.IntensityMix, run(zones = listOf(10.0, 20.0, 40.0, 300.0, 330.0))))
        assertNull(rating(StatKind.IntensityMix, run(zones = listOf(100.0, 100.0, 100.0, 100.0, 100.0))))
    }

    @Test
    fun comparisonsWithRecentWorkoutsNeedThree() {
        val usual = List(3) { run(speed = 3.0, load = 100.0) }
        assertEquals(Rating.Good, rating(StatKind.PaceVsRecent, run(speed = 3.2), usual))
        assertEquals(Rating.Ok, rating(StatKind.PaceVsRecent, run(speed = 3.02), usual))
        assertEquals(Rating.Info, rating(StatKind.PaceVsRecent, run(speed = 2.7), usual))
        assertEquals(Rating.Info, rating(StatKind.LoadVsRecent, run(load = 180.0), usual))
        assertNull(rating(StatKind.PaceVsRecent, run(speed = 3.2), usual.take(2)))
    }

    @Test
    fun whatNeedsWorkComesFirst() {
        val order = assess(run(cadence = 150.0, contact = 230.0, oscillation = 9.0, effect = 1.0), emptyList()).map { it.rating }
        assertEquals(listOf(Rating.Improve, Rating.Ok, Rating.Good, Rating.Info), order)
    }
}
