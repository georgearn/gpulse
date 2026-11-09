package app.pulse.core.data.repository

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import app.pulse.core.model.ColorPalette
import app.pulse.core.model.HealthFeature
import app.pulse.core.model.SportGroup
import app.pulse.core.model.ThemeMode
import app.pulse.core.model.UnitSystem
import app.pulse.core.model.UserPreferences
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.time.LocalDate
import javax.inject.Inject
import javax.inject.Singleton

interface UserPreferencesRepository {
    val preferences: Flow<UserPreferences>
    suspend fun setThemeMode(mode: ThemeMode)
    suspend fun setPalette(palette: ColorPalette)
    suspend fun setLanguageTag(tag: String)
    suspend fun setUnitSystem(system: UnitSystem?)
    suspend fun setHealthFeatures(features: Set<HealthFeature>)
    suspend fun setSportGroups(groups: Set<SportGroup>)
    suspend fun setKeyExpiresOn(date: LocalDate?)
    suspend fun setSetupDone(done: Boolean)
    suspend fun setHomeLayout(order: List<String>, hidden: Set<String>)
    suspend fun setMinHeartRate(bpm: Int?)
}

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "user_preferences")

@Singleton
internal class DataStoreUserPreferencesRepository @Inject constructor(
    @ApplicationContext private val context: Context,
) : UserPreferencesRepository {

    override val preferences: Flow<UserPreferences> = context.dataStore.data.map { prefs ->
        UserPreferences(
            themeMode = prefs[THEME_MODE].toEnumOrDefault(ThemeMode.System),
            palette = prefs[PALETTE].toEnumOrDefault(ColorPalette.GConnect),
            languageTag = prefs[LANGUAGE_TAG].orEmpty(),
            unitSystem = enumValues<UnitSystem>().firstOrNull { it.name == prefs[UNIT_SYSTEM] },
            setupDone = prefs[SETUP_DONE] ?: false,
            healthFeatures = prefs[HEALTH_FEATURES].orEmpty().mapNotNull { name -> HealthFeature.entries.firstOrNull { it.name == name } }.toSet(),
            sportGroups = prefs[SPORT_GROUPS].orEmpty().mapNotNull { name -> SportGroup.entries.firstOrNull { it.name == name } }.toSet(),
            keyExpiresOn = prefs[KEY_EXPIRES_ON]?.let(LocalDate::ofEpochDay),
            homeOrder = prefs[HOME_ORDER]?.split(",")?.filter { it.isNotBlank() }.orEmpty(),
            homeHidden = prefs[HOME_HIDDEN].orEmpty(),
            minHeartRate = prefs[MIN_HEART_RATE],
        )
    }

    override suspend fun setMinHeartRate(bpm: Int?) {
        context.dataStore.edit { if (bpm == null) it.remove(MIN_HEART_RATE) else it[MIN_HEART_RATE] = bpm }
    }

    override suspend fun setThemeMode(mode: ThemeMode) {
        context.dataStore.edit { it[THEME_MODE] = mode.name }
    }

    override suspend fun setPalette(palette: ColorPalette) {
        context.dataStore.edit { it[PALETTE] = palette.name }
    }

    override suspend fun setLanguageTag(tag: String) {
        context.dataStore.edit { it[LANGUAGE_TAG] = tag }
    }

    override suspend fun setUnitSystem(system: UnitSystem?) {
        context.dataStore.edit { if (system == null) it.remove(UNIT_SYSTEM) else it[UNIT_SYSTEM] = system.name }
    }

    override suspend fun setHealthFeatures(features: Set<HealthFeature>) {
        context.dataStore.edit { it[HEALTH_FEATURES] = features.map { feature -> feature.name }.toSet() }
    }

    override suspend fun setSportGroups(groups: Set<SportGroup>) {
        context.dataStore.edit { it[SPORT_GROUPS] = groups.map { group -> group.name }.toSet() }
    }

    override suspend fun setKeyExpiresOn(date: LocalDate?) {
        context.dataStore.edit { if (date == null) it.remove(KEY_EXPIRES_ON) else it[KEY_EXPIRES_ON] = date.toEpochDay() }
    }

    override suspend fun setSetupDone(done: Boolean) {
        context.dataStore.edit { it[SETUP_DONE] = done }
    }

    override suspend fun setHomeLayout(order: List<String>, hidden: Set<String>) {
        context.dataStore.edit {
            it[HOME_ORDER] = order.joinToString(",")
            it[HOME_HIDDEN] = hidden
        }
    }

    private companion object {
        val HOME_ORDER = stringPreferencesKey("home_order")
        val HOME_HIDDEN = stringSetPreferencesKey("home_hidden")
        val MIN_HEART_RATE = intPreferencesKey("min_heart_rate")
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val PALETTE = stringPreferencesKey("color_palette")
        val LANGUAGE_TAG = stringPreferencesKey("language_tag")
        val UNIT_SYSTEM = stringPreferencesKey("unit_system")
        val SETUP_DONE = booleanPreferencesKey("setup_done")
        val HEALTH_FEATURES = stringSetPreferencesKey("health_features")
        val SPORT_GROUPS = stringSetPreferencesKey("sport_groups")
        val KEY_EXPIRES_ON = longPreferencesKey("key_expires_on")
    }
}

private inline fun <reified E : Enum<E>> String?.toEnumOrDefault(default: E): E =
    enumValues<E>().firstOrNull { it.name == this } ?: default
