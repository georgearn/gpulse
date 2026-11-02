package app.pulse.core.data.repository

import app.pulse.core.data.store.GarminKeyStore
import app.pulse.core.garmin.ApiKeyRejectedException
import app.pulse.core.garmin.GarminApi
import app.pulse.core.garmin.GarminApiException
import java.io.IOException
import java.time.LocalDate
import javax.inject.Inject
import javax.inject.Singleton

enum class ConnectResult { Connected, KeyRejected, Offline, Failed }

/** The Personal API key: adding it, checking it, and forgetting it. */
interface GarminAccess {
    /** True while a key is stored, whether or not Garmin still accepts it. */
    fun hasKey(): Boolean

    /**
     * Stores the key if Garmin accepts it, and records the day it will stop working. A key that fails the check does not
     * replace the one stored before.
     */
    suspend fun connect(key: String, expiresOn: LocalDate): ConnectResult

    /** Forgets the key and everything fetched with it. */
    suspend fun disconnect()
}

@Singleton
internal class GarminAccessImpl @Inject constructor(
    private val keys: GarminKeyStore,
    private val api: GarminApi,
    private val preferences: UserPreferencesRepository,
    private val repository: GarminRepository,
) : GarminAccess {

    override fun hasKey(): Boolean = keys.hasKey()

    override suspend fun connect(key: String, expiresOn: LocalDate): ConnectResult {
        val previous = keys.apiKey()
        keys.save(key)
        val result = try {
            api.verifyKey()
            ConnectResult.Connected
        } catch (rejected: ApiKeyRejectedException) {
            ConnectResult.KeyRejected
        } catch (offline: IOException) {
            ConnectResult.Offline
        } catch (failed: GarminApiException) {
            ConnectResult.Failed
        }
        if (result == ConnectResult.Connected) {
            preferences.setKeyExpiresOn(expiresOn)
        } else if (previous != null) {
            keys.save(previous)
        } else {
            keys.clear()
        }
        return result
    }

    override suspend fun disconnect() {
        keys.clear()
        repository.clear()
        preferences.setKeyExpiresOn(null)
        preferences.setSetupDone(false)
    }
}
