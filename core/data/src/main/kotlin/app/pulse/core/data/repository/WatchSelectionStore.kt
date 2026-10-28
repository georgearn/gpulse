package app.pulse.core.data.repository

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

private val Context.watchDataStore: DataStore<Preferences> by preferencesDataStore(name = "watch_selection")

internal data class SelectedWatch(
    val address: String,
    val name: String,
    val firmware: String?,
    val lastSyncMillis: Long?,
)

@Singleton
internal class WatchSelectionStore @Inject constructor(
    @ApplicationContext private val context: Context,
) {
    val selected: Flow<SelectedWatch?> = context.watchDataStore.data.map { prefs ->
        prefs[ADDRESS]?.let { address ->
            SelectedWatch(address, prefs[NAME].orEmpty(), prefs[FIRMWARE], prefs[LAST_SYNC])
        }
    }

    suspend fun current(): SelectedWatch? = selected.first()

    suspend fun select(address: String, name: String) {
        context.watchDataStore.edit {
            it[ADDRESS] = address
            it[NAME] = name
            it.remove(FIRMWARE)
            it.remove(LAST_SYNC)
        }
    }

    suspend fun recordSync(name: String, firmware: String, timeMillis: Long) {
        context.watchDataStore.edit {
            if (name.isNotBlank()) it[NAME] = name
            it[FIRMWARE] = firmware
            it[LAST_SYNC] = timeMillis
        }
    }

    private companion object {
        val ADDRESS = stringPreferencesKey("address")
        val NAME = stringPreferencesKey("name")
        val FIRMWARE = stringPreferencesKey("firmware")
        val LAST_SYNC = longPreferencesKey("last_sync")
    }
}
