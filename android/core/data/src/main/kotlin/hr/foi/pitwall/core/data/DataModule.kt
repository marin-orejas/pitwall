package hr.foi.pitwall.core.data

import android.content.Context
import androidx.credentials.CredentialManager
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.preferencesDataStoreFile
import androidx.work.WorkManager
import com.google.firebase.auth.FirebaseAuth
import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import hr.foi.pitwall.core.domain.AuthSession
import hr.foi.pitwall.core.domain.DemoClock
import hr.foi.pitwall.core.domain.LeagueRepository
import hr.foi.pitwall.core.domain.PredictionRepository
import hr.foi.pitwall.core.domain.RaceRepository
import hr.foi.pitwall.core.domain.ReminderScheduler
import hr.foi.pitwall.core.domain.ReminderSettingsRepository
import hr.foi.pitwall.core.domain.ServerClock
import hr.foi.pitwall.core.domain.UserRepository
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
interface DataModule {
    @Binds
    fun bindUserRepository(repository: NetworkUserRepository): UserRepository

    @Binds
    fun bindRaceRepository(repository: NetworkRaceRepository): RaceRepository

    @Binds
    fun bindPredictionRepository(repository: NetworkPredictionRepository): PredictionRepository

    @Binds
    fun bindLeagueRepository(repository: NetworkLeagueRepository): LeagueRepository

    @Binds
    fun bindServerClock(clock: NetworkServerClock): ServerClock

    @Binds
    fun bindDemoClock(clock: NetworkDemoClock): DemoClock

    @Binds
    fun bindAuthSession(session: FirebaseAuthSession): AuthSession

    @Binds
    fun bindTokenProvider(session: FirebaseAuthSession): TokenProvider

    @Binds
    fun bindReminderSettingsRepository(repository: DataStoreReminderSettingsRepository): ReminderSettingsRepository

    @Binds
    fun bindReminderScheduler(scheduler: WorkManagerReminderScheduler): ReminderScheduler

    companion object {
        @Provides
        fun provideWorkManager(@ApplicationContext context: Context): WorkManager = WorkManager.getInstance(context)

        @Provides
        fun provideFirebaseAuth(): FirebaseAuth = FirebaseAuth.getInstance()

        @Provides
        fun provideCredentialManager(@ApplicationContext context: Context): CredentialManager =
            CredentialManager.create(context)

        @Provides
        @Singleton
        fun provideDataStore(@ApplicationContext context: Context): DataStore<Preferences> =
            PreferenceDataStoreFactory.create { context.preferencesDataStoreFile("settings") }
    }
}
