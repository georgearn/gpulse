package app.pulse.core.data.repository

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import app.pulse.core.model.HeroMode
import app.pulse.core.model.HomeMetric
import app.pulse.core.model.ColorPalette
import app.pulse.core.model.ThemeMode
import app.pulse.core.model.UnitSystem
import app.pulse.core.model.UserPreferences
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import javax.inject.Inject

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "user_preferences")

internal class DataStoreUserPreferencesRepository @Inject constructor(
    @ApplicationContext private val context: Context,
) : UserPreferencesRepository {

    override val preferences: Flow<UserPreferences> = context.dataStore.data.map { prefs ->
        UserPreferences(
            themeMode = prefs[THEME_MODE].toEnumOrDefault(ThemeMode.System),
            // Older versions stored two switches; they map onto the palette they were showing.
            palette = prefs[COLOR_PALETTE]?.let { stored -> ColorPalette.entries.firstOrNull { it.name == stored } } ?: when {
                // The first palette picker stored Pulse (black and white) and Teal under another key.
                prefs[PALETTE] == "Pulse" -> ColorPalette.GConnect
                prefs[PALETTE] == "Teal" || prefs[MATERIAL_PALETTE] == true -> ColorPalette.Pulse
                prefs[PALETTE] == "MaterialYou" || prefs[DYNAMIC_COLOR] == true -> ColorPalette.MaterialYou
                else -> ColorPalette.GConnect
            },
            languageTag = prefs[LANGUAGE_TAG].orEmpty(),
            unitSystem = prefs[UNIT_SYSTEM].toEnumOrDefault(UnitSystem.Metric),
            heroMode = prefs[HERO_MODE].toEnumOrDefault(HeroMode.Movement),
            homeMetrics = prefs[HOME_METRICS]?.let(::decodeMetrics) ?: HomeMetric.defaults,
            autoSync = prefs[AUTO_SYNC] ?: true,
            archiveSyncedFiles = prefs[ARCHIVE_SYNCED_FILES] ?: true,
            forwardNotifications = prefs[FORWARD_NOTIFICATIONS] ?: false,
            watchConnectionAlerts = prefs[WATCH_CONNECTION_ALERTS] ?: true,
            blockedNotificationApps = prefs[BLOCKED_NOTIFICATION_APPS].orEmpty(),
            weatherCity = prefs[WEATHER_CITY].orEmpty(),
        )
    }

    override suspend fun setWeatherCity(city: String) {
        context.dataStore.edit { it[WEATHER_CITY] = city.trim() }
    }

    override suspend fun setNotificationAppBlocked(packageName: String, blocked: Boolean) {
        context.dataStore.edit {
            val current = it[BLOCKED_NOTIFICATION_APPS].orEmpty()
            it[BLOCKED_NOTIFICATION_APPS] = if (blocked) current + packageName else current - packageName
        }
    }

    override suspend fun setNotificationAppsBlocked(packageNames: Set<String>, blocked: Boolean) {
        context.dataStore.edit {
            val current = it[BLOCKED_NOTIFICATION_APPS].orEmpty()
            it[BLOCKED_NOTIFICATION_APPS] = if (blocked) current + packageNames else current - packageNames
        }
    }

    override suspend fun setForwardNotifications(enabled: Boolean) {
        context.dataStore.edit { it[FORWARD_NOTIFICATIONS] = enabled }
    }

    override suspend fun setWatchConnectionAlerts(enabled: Boolean) {
        context.dataStore.edit { it[WATCH_CONNECTION_ALERTS] = enabled }
    }

    override suspend fun setArchiveSyncedFiles(enabled: Boolean) {
        context.dataStore.edit { it[ARCHIVE_SYNCED_FILES] = enabled }
    }

    override suspend fun setAutoSync(enabled: Boolean) {
        context.dataStore.edit { it[AUTO_SYNC] = enabled }
    }

    override suspend fun setThemeMode(mode: ThemeMode) {
        context.dataStore.edit { it[THEME_MODE] = mode.name }
    }

    override suspend fun setPalette(palette: ColorPalette) {
        context.dataStore.edit { it[COLOR_PALETTE] = palette.name }
    }

    override suspend fun setLanguageTag(tag: String) {
        context.dataStore.edit { it[LANGUAGE_TAG] = tag }
    }

    override suspend fun setUnitSystem(system: UnitSystem) {
        context.dataStore.edit { it[UNIT_SYSTEM] = system.name }
    }

    override suspend fun setHeroMode(mode: HeroMode) {
        context.dataStore.edit { it[HERO_MODE] = mode.name }
    }

    override suspend fun setHomeMetrics(metrics: List<HomeMetric>) {
        context.dataStore.edit { it[HOME_METRICS] = metrics.joinToString(",") { metric -> metric.name } }
    }

    private fun decodeMetrics(raw: String): List<HomeMetric> =
        raw.split(",").mapNotNull { name -> HomeMetric.entries.firstOrNull { it.name == name } }

    private companion object {
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val DYNAMIC_COLOR = booleanPreferencesKey("dynamic_color")
        val MATERIAL_PALETTE = booleanPreferencesKey("material_palette")
        val PALETTE = stringPreferencesKey("palette")
        val COLOR_PALETTE = stringPreferencesKey("color_palette")
        val LANGUAGE_TAG = stringPreferencesKey("language_tag")
        val UNIT_SYSTEM = stringPreferencesKey("unit_system")
        val HERO_MODE = stringPreferencesKey("hero_mode")
        val HOME_METRICS = stringPreferencesKey("home_metrics")
        val AUTO_SYNC = booleanPreferencesKey("auto_sync")
        val ARCHIVE_SYNCED_FILES = booleanPreferencesKey("archive_synced_files")
        val FORWARD_NOTIFICATIONS = booleanPreferencesKey("forward_notifications")
        val WATCH_CONNECTION_ALERTS = booleanPreferencesKey("watch_connection_alerts")
        val BLOCKED_NOTIFICATION_APPS = stringSetPreferencesKey("blocked_notification_apps")
        val WEATHER_CITY = stringPreferencesKey("weather_city")
    }
}

private inline fun <reified E : Enum<E>> String?.toEnumOrDefault(default: E): E =
    enumValues<E>().firstOrNull { it.name == this } ?: default
