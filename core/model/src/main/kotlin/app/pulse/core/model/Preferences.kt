package app.pulse.core.model

import java.time.LocalDate

enum class ThemeMode { System, Light, Dark }

/** GConnect is black, white and Candy Blue, after Garmin Connect; Pulse is the app's own teal; MaterialYou follows the wallpaper. */
enum class ColorPalette { GConnect, Pulse, MaterialYou }

enum class UnitSystem { Metric, Imperial }

/** The kinds of health data the app can show, besides the steps and activity totals that are always on. */
enum class HealthFeature { Sleep, Heart, Stress, Breathing, Hrv, Weight, Hydration, Nutrition, FitnessAge }

data class UserPreferences(
    val themeMode: ThemeMode = ThemeMode.System,
    val palette: ColorPalette = ColorPalette.GConnect,
    val languageTag: String = "",
    /** Null follows the account's own setting at Garmin. */
    val unitSystem: UnitSystem? = null,
    /** False until the first setup has been finished. */
    val setupDone: Boolean = false,
    val healthFeatures: Set<HealthFeature> = emptySet(),
    val sportGroups: Set<SportGroup> = emptySet(),
    /** The day the stored Personal API key stops working, as the user chose it when adding the key. */
    val keyExpiresOn: LocalDate? = null,
)
