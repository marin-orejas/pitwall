package hr.foi.pitwall.core.data

import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import kotlinx.serialization.json.Json
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import retrofit2.Retrofit
import retrofit2.converter.kotlinx.serialization.asConverterFactory
import retrofit2.create
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object NetworkModule {
    @Provides
    @Singleton
    fun provideOkHttpClient(tokenProvider: TokenProvider): OkHttpClient =
        OkHttpClient.Builder()
            .addInterceptor(AuthTokenInterceptor(tokenProvider, BuildConfig.BASE_URL.toHttpUrl().host))
            .build()

    @Provides
    @Singleton
    fun provideRetrofit(client: OkHttpClient): Retrofit = createRetrofit(BuildConfig.BASE_URL, client)

    @Provides
    @Singleton
    fun provideUserApi(retrofit: Retrofit): UserApi = retrofit.create()

    @Provides
    @Singleton
    fun provideRaceApi(retrofit: Retrofit): RaceApi = retrofit.create()

    @Provides
    @Singleton
    fun providePredictionApi(retrofit: Retrofit): PredictionApi = retrofit.create()

    @Provides
    @Singleton
    fun provideLeagueApi(retrofit: Retrofit): LeagueApi = retrofit.create()

    @Provides
    @Singleton
    fun provideTimeApi(retrofit: Retrofit): TimeApi = retrofit.create()

    @Provides
    @Singleton
    fun provideDevClockApi(retrofit: Retrofit): DevClockApi = retrofit.create()

    internal fun createRetrofit(baseUrl: String, client: OkHttpClient): Retrofit {
        val json = Json { ignoreUnknownKeys = true }
        return Retrofit.Builder()
            .baseUrl(baseUrl)
            .client(client)
            .addConverterFactory(json.asConverterFactory("application/json".toMediaType()))
            .build()
    }
}
