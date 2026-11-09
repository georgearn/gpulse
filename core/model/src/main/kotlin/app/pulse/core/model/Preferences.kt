package app.pulse.core.model

import java.time.LocalDate

enum class ThemeMode { System, Light, Dark }

/** GConnect is black, white and Candy Blue, after Garmin Connect; Pulse is the app's own teal; MaterialYou follows the wallpaper. */
enum class ColorPalette { GConnect, Pulse, MaterialYou }

enum class UnitSystem { Metric, Imperial }

/** The kinds of health data the app can show, besides the steps and activity totals that are always on. */
enum class HealthFeature { Sleep, Heart, Stress, Breathing, Hrv, Weight, Hydration, Nutrition, FitnessAge, BodyBattery }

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
    /** The order of the blocks on Home, by key; blocks missing from it follow in their usual order. */
    val homeOrder: List<String> = emptyList(),
    /** Blocks on Home the user switched off. */
    val homeHidden: Set<String> = emptySet(),
    /** Heart rates below this are treated as false readings, for example from a watch lying on a sofa; null keeps everything. */
    val minHeartRate: Int? = null,
)

/** The subjects of the Health tab: the activity totals that are always there, plus each optional health feature. */
enum class HealthTopic(val feature: HealthFeature?) {
    Activity(null),
    Sleep(HealthFeature.Sleep),
    Heart(HealthFeature.Heart),
    Stress(HealthFeature.Stress),
    Breathing(HealthFeature.Breathing),
    Hrv(HealthFeature.Hrv),
    Weight(HealthFeature.Weight),
    Hydration(HealthFeature.Hydration),
    Nutrition(HealthFeature.Nutrition),
    FitnessAge(HealthFeature.FitnessAge),
    BodyBattery(HealthFeature.BodyBattery),
}
