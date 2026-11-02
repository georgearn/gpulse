package app.pulse.feature.home

import android.graphics.Bitmap
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.graphics.asAndroidBitmap
import app.pulse.core.designsystem.theme.PulseTheme
import app.pulse.core.model.ActivityDetail
import app.pulse.core.model.DaySummary
import app.pulse.core.model.HealthFeature
import app.pulse.core.model.SportGroup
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
@Config(sdk = [35], qualifiers = "w411dp-h1800dp-xxhdpi")
class HomeScreenshotTest {
    @get:Rule
    val rule = createComposeRule()

    private fun day(back: Int, steps: Int?) = DaySummary(
        date = LocalDate.now().minusDays(back.toLong()), steps = steps, stepGoal = 12_000, distanceMeters = (steps ?: 0) * 0.8,
        floorsUp = 8, caloriesActive = 540, restingHeartRate = 66, minHeartRate = 54, maxHeartRate = 131, stressAverage = 31,
        respirationAverage = 14, spo2Average = 95, hydrationMl = 2_100, hydrationGoalMl = 2_000, moderateMinutes = 12, vigorousMinutes = 5,
    )

    @Test
    fun home() {
        val days = listOf(9_400, 11_800, 6_100, null, 13_200, 8_800, 9_324).mapIndexed { index, steps -> day(6 - index, steps) }
        val dates14 = (13 downTo 0).map { LocalDate.now().minusDays(it.toLong()) }
        val days14 = dates14.mapIndexed { index, _ -> if (index == 5) null else day(13 - index, 6_000 + (index * 997) % 7_000) }
        val state = HomeUiState(
            loaded = true,
            today = days.last(),
            lastSeven = days,
            intensityWeek = 74,
            intensityGoal = 150,
            features = setOf(HealthFeature.Heart, HealthFeature.Stress, HealthFeature.Sleep, HealthFeature.Weight, HealthFeature.Hydration, HealthFeature.FitnessAge),
            weight = app.pulse.core.model.WeightEntry(LocalDate.now(), 0L, 91.4, null, null, null, null, null),
            weightChangeKg = 0.1,
            sleep = app.pulse.core.model.SleepNight(LocalDate.now(), 0L, 0L, 27_000, 5_000, 12_000, 6_000, 2_000, 3, 52, 94, 14, 18, 480),
            weekStrip = listOf(SportGroup.Running, null, SportGroup.Cardio, null, SportGroup.Running, null, null),
            fitnessAge = app.pulse.core.model.FitnessAge(null, 31.9, 32, 25.6, 31.9, emptyList()),
            week = WeekTotals(3, 3_900, 9_300.0, listOf(SportTotal(SportGroup.Running, 2, 2_400, 7_500.0), SportTotal(SportGroup.Cardio, 1, 1_500, 0.0))),
            keyBanner = KeyBanner.Expiring(9),
            blocks = orderedBlocks(setOf(HealthFeature.Heart, HealthFeature.Stress, HealthFeature.Sleep, HealthFeature.Weight, HealthFeature.Hydration, HealthFeature.FitnessAge), emptyList()),
            charts = listOf(
                HeroChartData(HeroChart.Steps, dates14, days14.map { it?.steps?.toFloat() }),
                HeroChartData(HeroChart.Calories, dates14, days14.map { it?.caloriesTotal?.toFloat() }),
                HeroChartData(HeroChart.Heart, dates14, days14.map { it?.restingHeartRate?.toFloat() }),
                HeroChartData(HeroChart.Stress, dates14, days14.map { it?.stressAverage?.toFloat() }),
                HeroChartData(HeroChart.Sleep, dates14, dates14.map { 25_000f + it.dayOfMonth * 100 }),
                HeroChartData(HeroChart.Weight, dates14, dates14.map { 91f + it.dayOfMonth % 3 * 0.1f }),
                HeroChartData(HeroChart.Hydration, dates14, dates14.map { 1_500f + it.dayOfMonth * 20 }),
            ),
            lastUpdatedMillis = System.currentTimeMillis() - 5 * 60_000,
        )
        rule.setContent { PulseTheme { HomeContent(state, {}, {}, {}, {}, {}) } }
        val bitmap = rule.onRoot().captureToImage().asAndroidBitmap()
        val file = File("build/screenshots/home.png").apply { parentFile?.mkdirs() }
        file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }
}
