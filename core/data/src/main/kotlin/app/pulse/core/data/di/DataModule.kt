package app.pulse.core.data.di

import app.pulse.core.data.repository.DataStoreUserPreferencesRepository
import app.pulse.core.data.repository.GarminAccess
import app.pulse.core.data.repository.GarminAccessImpl
import app.pulse.core.data.repository.GarminRepository
import app.pulse.core.data.repository.GarminRepositoryImpl
import app.pulse.core.data.repository.UserPreferencesRepository
import app.pulse.core.data.store.GarminKeyStore
import app.pulse.core.garmin.GarminApi
import app.pulse.core.garmin.PersonalApiClient
import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
internal abstract class DataModule {
    @Binds @Singleton
    abstract fun bindGarmin(impl: GarminRepositoryImpl): GarminRepository

    @Binds @Singleton
    abstract fun bindAccess(impl: GarminAccessImpl): GarminAccess

    @Binds @Singleton
    abstract fun bindPreferences(impl: DataStoreUserPreferencesRepository): UserPreferencesRepository

    companion object {
        @Provides @Singleton
        fun provideClient(keys: GarminKeyStore): PersonalApiClient = PersonalApiClient(keys)

        @Provides @Singleton
        fun provideApi(client: PersonalApiClient): GarminApi = GarminApi(client)
    }
}
