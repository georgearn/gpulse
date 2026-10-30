package app.pulse.core.model

enum class ThemeMode { System, Light, Dark }

/** GConnect is black, white and Candy Blue, after Garmin Connect; Pulse is the app's own teal; MaterialYou follows the wallpaper. */
enum class ColorPalette { GConnect, Pulse, MaterialYou }

enum class HeroMode { Movement }

enum class UnitSystem { Metric, Imperial }

data class UserPreferences(
    val themeMode: ThemeMode = ThemeMode.System,
    val palette: ColorPalette = ColorPalette.GConnect,
    val languageTag: String = "",
    val unitSystem: UnitSystem = UnitSystem.Metric,
    val heroMode: HeroMode = HeroMode.Movement,
    val homeMetrics: List<HomeMetric> = HomeMetric.defaults,
    val autoSync: Boolean = true,
    /** Mark files stored on the phone as archived on the watch, which frees its space. */
    val archiveSyncedFiles: Boolean = true,
    val forwardNotifications: Boolean = false,
    /** Post a phone notification when the live link to the watch drops and when it comes back. */
    val watchConnectionAlerts: Boolean = true,
    /** Apps whose notifications stay on the phone; everything else is forwarded. */
    val blockedNotificationApps: Set<String> = emptySet(),
    /** City whose weather goes to the watch; empty means the position the watch itself reports. */
    val weatherCity: String = "",
)
