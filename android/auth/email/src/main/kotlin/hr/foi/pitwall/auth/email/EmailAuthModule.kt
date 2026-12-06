package hr.foi.pitwall.auth.email

import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import dagger.multibindings.IntoSet
import hr.foi.pitwall.core.auth.AuthProvider

@Module
@InstallIn(SingletonComponent::class)
internal interface EmailAuthModule {
    @Binds
    @IntoSet
    fun bindAuthProvider(provider: EmailAuthProvider): AuthProvider

    @Binds
    fun bindEmailAuthClient(client: FirebaseEmailAuthClient): EmailAuthClient
}
