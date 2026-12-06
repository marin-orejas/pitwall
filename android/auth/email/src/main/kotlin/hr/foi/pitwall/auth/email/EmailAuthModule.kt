package hr.foi.pitwall.auth.email

import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent

@Module
@InstallIn(SingletonComponent::class)
interface EmailAuthModule {
    @Binds
    fun bindEmailAuthClient(client: FirebaseEmailAuthClient): EmailAuthClient
}
