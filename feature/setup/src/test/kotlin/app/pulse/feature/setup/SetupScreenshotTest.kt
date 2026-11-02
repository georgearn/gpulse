package app.pulse.feature.setup

import android.graphics.Bitmap
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.dp
import app.pulse.core.designsystem.theme.PulseTheme
import app.pulse.core.model.HealthFeature
import app.pulse.core.model.SportGroup
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w411dp-h2300dp-xxhdpi")
class SetupScreenshotTest {
    @get:Rule
    val rule = createComposeRule()

    private fun save(name: String) {
        val bitmap = rule.onRoot().captureToImage().asAndroidBitmap()
        File("build/screenshots/$name.png").apply { parentFile?.mkdirs() }.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    @Test
    fun keyEntry() {
        rule.setContent {
            PulseTheme { Column(Modifier.padding(20.dp)) { KeyEntryForm("secret", {}, 365, {}, KeyProblem.Rejected, true, "Connect", {}) } }
        }
        save("key-entry")
    }

    @Test
    fun keyScreenDark() {
        rule.setContent {
            PulseTheme(darkTheme = true) {
                Column(Modifier.padding(20.dp)) {
                    androidx.compose.material3.Text("Paste your key", style = androidx.compose.material3.MaterialTheme.typography.headlineLarge)
                    KeyEntryForm("secret", {}, 365, {}, null, true, "Connect", {})
                }
            }
        }
        save("key-screen-dark")
    }

    @Test
    fun featurePicker() {
        rule.setContent {
            PulseTheme {
                Column(Modifier.padding(20.dp)) {
                    FeaturePicker(
                        health = setOf(HealthFeature.Heart, HealthFeature.Stress, HealthFeature.Weight),
                        sports = setOf(SportGroup.Running, SportGroup.Cardio),
                        dataFound = setOf(HealthFeature.Heart, HealthFeature.Stress, HealthFeature.Weight, HealthFeature.FitnessAge),
                        workoutCounts = mapOf(SportGroup.Running to 16, SportGroup.Cardio to 3),
                        onHealth = { _, _ -> },
                        onSport = { _, _ -> },
                    )
                }
            }
        }
        save("feature-picker")
    }
}
