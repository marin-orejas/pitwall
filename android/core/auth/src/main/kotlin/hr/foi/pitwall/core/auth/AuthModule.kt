package hr.foi.pitwall.core.auth

import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import dagger.multibindings.Multibinds

@Module
@InstallIn(SingletonComponent::class)
interface AuthModule {
    @Multibinds
    fun authProviders(): Set<AuthProvider>
}
