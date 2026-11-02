package app.pulse.feature.metrics

import android.graphics.Bitmap
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.FitnessCenter
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.MonitorHeart
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Text
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.dp
import app.pulse.core.designsystem.theme.PulseTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w411dp-h420dp-xxhdpi")
class NavBarScreenshotTest {
    @get:Rule
    val rule = createComposeRule()

    private val items = listOf("Home" to Icons.Outlined.Home, "Calendar" to Icons.Outlined.CalendarMonth, "Health" to Icons.Outlined.MonitorHeart, "Training" to Icons.Outlined.FitnessCenter, "Settings" to Icons.Outlined.Settings)

    private fun render(name: String, dark: Boolean) {
        rule.setContent {
            PulseTheme(darkTheme = dark) {
                Column(Modifier.padding(vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                    // Current: flat container, solid Candy Blue indicator.
                    NavigationBar(containerColor = MaterialTheme.colorScheme.surfaceContainerLowest) {
                        items.forEachIndexed { index, (label, icon) ->
                            NavigationBarItem(
                                selected = index == 0, onClick = {}, icon = { Icon(icon, null) }, label = { Text(label) },
                                colors = NavigationBarItemDefaults.colors(
                                    indicatorColor = MaterialTheme.colorScheme.secondary,
                                    selectedIconColor = MaterialTheme.colorScheme.onSecondary,
                                    selectedTextColor = MaterialTheme.colorScheme.onSurface,
                                ),
                            )
                        }
                    }
                    // Material default: tonal container, soft pill indicator.
                    NavigationBar {
                        items.forEachIndexed { index, (label, icon) ->
                            NavigationBarItem(selected = index == 0, onClick = {}, icon = { Icon(icon, null) }, label = { Text(label) })
                        }
                    }
                }
            }
        }
        val bitmap = rule.onRoot().captureToImage().asAndroidBitmap()
        File("build/screenshots/$name.png").apply { parentFile?.mkdirs() }.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    @Test fun light() = render("nav-light", false)

    @Test fun dark() = render("nav-dark", true)
}
