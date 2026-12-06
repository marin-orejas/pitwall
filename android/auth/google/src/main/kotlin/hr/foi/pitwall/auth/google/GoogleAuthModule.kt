package hr.foi.pitwall.auth.google

import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent

@Module
@InstallIn(SingletonComponent::class)
internal interface GoogleAuthModule {
    @Binds
    fun bindGoogleCredentialSource(source: CredentialManagerGoogleCredentialSource): GoogleCredentialSource

    @Binds
    fun bindGoogleAuthClient(client: FirebaseGoogleAuthClient): GoogleAuthClient
}
