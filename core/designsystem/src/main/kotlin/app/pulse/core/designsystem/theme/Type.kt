package app.pulse.core.designsystem.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import app.pulse.core.designsystem.R

// Garmin pairs Knockout (headlines, unlicensed here) with Roboto (body). Oswald is the style guide's own web substitute for Knockout.
@OptIn(ExperimentalTextApi::class)
private fun oswald(weight: FontWeight) = Font(
    R.font.oswald,
    weight = weight,
    variationSettings = FontVariation.Settings(FontVariation.weight(weight.weight)),
)

internal val HeadlineFamily = FontFamily(
    oswald(FontWeight.Normal),
    oswald(FontWeight.Medium),
    oswald(FontWeight.SemiBold),
    oswald(FontWeight.Bold),
)

private val Base = Typography()

private fun TextStyle.headline(weight: FontWeight = FontWeight.Medium) =
    copy(fontFamily = HeadlineFamily, fontWeight = weight)

private fun TextStyle.tracked() = copy(letterSpacing = 0.8.sp)

internal val PulseTypography = Typography(
    displayLarge = Base.displayLarge.headline(),
    displayMedium = Base.displayMedium.headline(),
    displaySmall = Base.displaySmall.headline(),
    headlineLarge = Base.headlineLarge.headline(),
    headlineMedium = Base.headlineMedium.headline(),
    headlineSmall = Base.headlineSmall.headline(),
    titleLarge = Base.titleLarge.headline(),
    titleMedium = Base.titleMedium.copy(fontWeight = FontWeight.Medium),
    titleSmall = Base.titleSmall.copy(fontWeight = FontWeight.Medium),
    labelLarge = Base.labelLarge,
    labelMedium = Base.labelMedium.tracked(),
    labelSmall = Base.labelSmall.tracked(),
)
