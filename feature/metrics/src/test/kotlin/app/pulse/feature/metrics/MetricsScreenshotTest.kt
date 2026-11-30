package app.pulse.feature.metrics

import android.graphics.Bitmap
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.dp
import app.pulse.core.designsystem.theme.PulseTheme
import app.pulse.core.model.DaySummary
import app.pulse.core.model.Activity
import app.pulse.core.model.HeartRateZones
import app.pulse.core.model.SportGroup
import java.time.LocalDateTime
import app.pulse.core.model.FitnessAge
import app.pulse.core.model.FitnessAgeFactor
import app.pulse.core.model.HealthTopic
import app.pulse.core.model.SleepNight
import app.pulse.core.model.WeightEntry
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.time.LocalDate

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w411dp-h1500dp-xxhdpi")
class MetricsScreenshotTest {
    @get:Rule
    val rule = createComposeRule()

    private fun save(name: String) {
        val bitmap = rule.onRoot().captureToImage().asAndroidBitmap()
        File("build/screenshots/$name.png").apply { parentFile?.mkdirs() }.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    private val dates = (6 downTo 0).map { LocalDate.now().minusDays(it.toLong()) }

    private fun state(topic: HealthTopic) = DetailUiState(
        topic = topic,
        dates = dates,
        days = dates.mapIndexed { index, date ->
            if (index == 3) null else DaySummary(
                date = date, steps = 6_000 + index * 1_100, stepGoal = 10_000, distanceMeters = 5_000.0 + index * 700, floorsUp = 6 + index, caloriesTotal = 2_800,
                caloriesActive = 500, caloriesResting = 2_300, restingHeartRate = 64 + index % 3, minHeartRate = 52, maxHeartRate = 120, stressAverage = 25 + index * 3,
                bodyBatteryHigh = 80 - index * 3, bodyBatteryLow = 22 + index, bodyBatteryLatest = 40 + index * 4, bodyBatteryCharged = 55, bodyBatteryDrained = 48, floorsDown = 5, respirationMin = 10, respirationMax = 19, wornSeconds = 80_000,
                stressMax = 80, stressRestShare = 0.3, stressLowShare = 0.4, stressMediumShare = 0.2, stressHighShare = 0.1, moderateMinutes = 10, vigorousMinutes = 4,
            )
        },
        sleep = dates.takeLast(5).map { SleepNight(it, 0L, 0L, 25_000, 5_000, 12_000, 6_000, 2_000, 3, 52, 94, 14, 18, 480) },
        weight = dates.takeLast(4).mapIndexed { i, date -> WeightEntry(date, i.toLong(), 91.0 + i * 0.1, 27.0, null, null, null, null) },
        fitnessAge = FitnessAge(
            LocalDate.now().minusDays(1), 31.94, 32, 25.66, 31.32,
            listOf(
                FitnessAgeFactor("bmi", 27.0, 21.0, 28.85, 1), FitnessAgeFactor("rhr", 68.0, 65.0, 31.70, 4),
                FitnessAgeFactor("vigorousDaysAvg", 0.8, 3.0, 30.00, 3), FitnessAgeFactor("vigorousMinutesAvg", 26.3, 75.0, 30.00, 2),
            ),
        ),
        zones = HeartRateZones(listOf(108, 118, 138, 158, 177), 197, 108, 170),
        fitnessHistory = listOf(
            FitnessAge(LocalDate.now().minusDays(15), 31.0, 32, 25.66, null, listOf(FitnessAgeFactor("bmi", 27.2, 21.0, 28.4), FitnessAgeFactor("rhr", 70.0, 65.0, 30.7), FitnessAgeFactor("vigorousDaysAvg", 1.4, 3.0, 29.2), FitnessAgeFactor("vigorousMinutesAvg", 41.0, 75.0, 29.2))),
            FitnessAge(LocalDate.now().minusDays(8), 31.32, 32, 25.66, 31.0, listOf(FitnessAgeFactor("bmi", 27.1, 21.0, 28.5), FitnessAgeFactor("rhr", 69.0, 65.0, 31.0), FitnessAgeFactor("vigorousDaysAvg", 1.2, 3.0, 29.7), FitnessAgeFactor("vigorousMinutesAvg", 33.0, 75.0, 29.7))),
            FitnessAge(LocalDate.now().minusDays(1), 31.94, 32, 25.66, 31.32, listOf(FitnessAgeFactor("bmi", 27.0, 21.0, 28.85), FitnessAgeFactor("rhr", 68.0, 65.0, 31.70), FitnessAgeFactor("vigorousDaysAvg", 0.8, 3.0, 30.00), FitnessAgeFactor("vigorousMinutesAvg", 26.3, 75.0, 30.00))),
        ),
        activities = listOf(
            Activity(
                id = 1, name = "Run", typeKey = "running", sport = SportGroup.Running, startedAt = LocalDateTime.now().minusDays(1), durationSeconds = 2400.0, movingSeconds = null,
                distanceMeters = 6000.0, averageSpeed = 3.0, maxSpeed = null, averageHeartRate = 156, maxHeartRate = 182, calories = 400, steps = null, elevationGain = null,
                elevationLoss = null, averageCadence = null, maxCadence = null, averagePower = null, maxPower = null, normalizedPower = null, strideLengthCm = null,
                groundContactMs = null, verticalOscillationCm = null, verticalRatio = null, aerobicEffect = null, anaerobicEffect = null, trainingEffectLabel = null,
                trainingLoad = null, bodyBatteryChange = null, lapCount = null, locationName = null, isPersonalRecord = false, isManual = false,
                heartRateZoneSeconds = listOf(120.0, 600.0, 900.0, 600.0, 180.0), bestSplits = emptyList(), strokes = null,
            ),
        ),
        latestWeightKg = 91.4,
        selected = dates.last(),
    )

    private fun render(name: String, topic: HealthTopic, body: @androidx.compose.runtime.Composable (DetailUiState) -> Unit) {
        val state = state(topic)
        rule.setContent { PulseTheme { Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) { body(state) } } }
        save(name)
    }

    @Test fun activity() = render("activity", HealthTopic.Activity) { ActivityDetail(it) {} }

    @Test fun heart() = render("heart", HealthTopic.Heart) { HeartDetail(it) {} }

    @Test fun battery() = render("battery", HealthTopic.BodyBattery) { BodyBatteryDetail(it) }

    @Test fun stress() = render("stress", HealthTopic.Stress) { StressDetail(it) {} }

    @Test fun sleep() = render("sleep", HealthTopic.Sleep) { SleepDetail(it) {} }

    @Test fun weight() = render("weight", HealthTopic.Weight) { WeightDetail(it) }

    @Test fun fitnessAge() = render("fitness-age", HealthTopic.FitnessAge) { FitnessAgeDetail(it) }

    @Test fun fitnessAgeSingleReading() = render("fitness-age-single", HealthTopic.FitnessAge) { FitnessAgeDetail(it.copy(fitnessHistory = it.fitnessHistory.takeLast(1))) }
}
