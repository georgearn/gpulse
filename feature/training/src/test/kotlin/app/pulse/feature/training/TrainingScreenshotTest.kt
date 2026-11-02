package app.pulse.feature.training

import android.graphics.Bitmap
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.dp
import app.pulse.core.designsystem.theme.PulseTheme
import app.pulse.core.model.Activity
import app.pulse.core.model.SportGroup
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.time.LocalDateTime

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w411dp-h1400dp-xxhdpi")
class TrainingScreenshotTest {
    @get:Rule
    val rule = createComposeRule()

    private fun activity(id: Long, name: String, sport: SportGroup, meters: Double?) = Activity(
        id = id, name = name, typeKey = "running", sport = sport, startedAt = LocalDateTime.of(2026, 10, 28, 18, 39), durationSeconds = 663.0, movingSeconds = null,
        distanceMeters = meters, averageSpeed = 3.0, maxSpeed = null, averageHeartRate = 171, maxHeartRate = 182, calories = 179, steps = 1836, elevationGain = null,
        elevationLoss = null, averageCadence = null, maxCadence = null, averagePower = null, maxPower = null, normalizedPower = null, strideLengthCm = null,
        groundContactMs = null, verticalOscillationCm = null, verticalRatio = null, aerobicEffect = 3.1, anaerobicEffect = 0.4, trainingEffectLabel = "TEMPO",
        trainingLoad = 67.0, bodyBatteryChange = null, lapCount = 3, locationName = null, isPersonalRecord = false, isManual = false,
        heartRateZoneSeconds = emptyList(), bestSplits = emptyList(), strokes = null,
    )

    @Test
    fun workoutCards() {
        rule.setContent {
            PulseTheme(darkTheme = false) {
                Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    WorkoutCard(activity(1, "Treadmill run", SportGroup.Running, 2020.0)) {}
                    WorkoutCard(activity(2, "Indoor rowing", SportGroup.Cardio, null)) {}
                }
            }
        }
        val bitmap = rule.onRoot().captureToImage().asAndroidBitmap()
        File("build/screenshots/workout-cards.png").apply { parentFile?.mkdirs() }.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    @Test
    fun analysis() {
        val base = activity(1, "Treadmill run", SportGroup.Running, 2020.0)
        val run = base.copy(
            averageCadence = 167.1, groundContactMs = 261.9, verticalOscillationCm = 8.96, verticalRatio = 7.88, strideLengthCm = 113.6,
            aerobicEffect = 3.1, heartRateZoneSeconds = listOf(12.0, 17.0, 34.0, 273.0, 319.0), averageSpeed = 3.05, trainingLoad = 67.7,
        )
        val usual = List(5) { base.copy(averageSpeed = 2.9, trainingLoad = 90.0) }
        rule.setContent { PulseTheme(darkTheme = false) { Column(Modifier.padding(20.dp)) { Analysis(assess(run, usual)) } } }
        val bitmap = rule.onRoot().captureToImage().asAndroidBitmap()
        File("build/screenshots/analysis.png").apply { parentFile?.mkdirs() }.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }
}
