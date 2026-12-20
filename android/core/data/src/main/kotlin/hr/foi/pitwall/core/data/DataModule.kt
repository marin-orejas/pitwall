package hr.foi.pitwall.core.data

import com.google.firebase.auth.FirebaseAuth
import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import hr.foi.pitwall.core.domain.AuthSession
import hr.foi.pitwall.core.domain.LeagueRepository
import hr.foi.pitwall.core.domain.PredictionRepository
import hr.foi.pitwall.core.domain.RaceRepository
import hr.foi.pitwall.core.domain.ServerClock
import hr.foi.pitwall.core.domain.UserRepository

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
    fun bindAuthSession(session: FirebaseAuthSession): AuthSession

    @Binds
    fun bindTokenProvider(session: FirebaseAuthSession): TokenProvider

    companion object {
        @Provides
        fun provideFirebaseAuth(): FirebaseAuth = FirebaseAuth.getInstance()
    }
}
