package hr.foi.pitwall.auth.google

import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import dagger.multibindings.IntoSet
import hr.foi.pitwall.core.auth.AuthProvider

@Module
@InstallIn(SingletonComponent::class)
internal interface GoogleAuthModule {
    @Binds
    @IntoSet
    fun bindAuthProvider(provider: GoogleAuthProvider): AuthProvider

    @Binds
    fun bindGoogleCredentialSource(source: CredentialManagerGoogleCredentialSource): GoogleCredentialSource

    @Binds
    fun bindGoogleAuthClient(client: FirebaseGoogleAuthClient): GoogleAuthClient
}
