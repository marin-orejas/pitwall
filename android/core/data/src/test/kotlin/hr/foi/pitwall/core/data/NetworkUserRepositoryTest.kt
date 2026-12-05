package hr.foi.pitwall.core.data

import hr.foi.pitwall.core.domain.UserProfile
import kotlinx.coroutines.test.runTest
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import okhttp3.OkHttpClient
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import retrofit2.create
import java.io.IOException

class NetworkUserRepositoryTest {
    private val server = MockWebServer()

    @Before
    fun startServer() {
        server.start()
    }

    @After
    fun stopServer() {
        server.close()
    }

    private fun repository(
        tokenProvider: TokenProvider = TokenProvider { "test-id-token" },
        apiHost: String = server.hostName,
    ): NetworkUserRepository {
        val client = OkHttpClient.Builder()
            .addInterceptor(AuthTokenInterceptor(tokenProvider, apiHost))
            .build()
        val retrofit = NetworkModule.createRetrofit(server.url("/").toString(), client)
        return NetworkUserRepository(retrofit.create())
    }

    private fun enqueueProfile() {
        server.enqueue(
            MockResponse.Builder()
                .code(200)
                .addHeader("Content-Type", "application/json")
                .body(
                    """{"id":7,"email":"ana@example.com","displayName":"Ana","createdAt":"2026-12-05T10:00:00+00:00"}""",
                )
                .build(),
        )
    }

    @Test
    fun sendsTheIdTokenInTheAuthorizationHeader() = runTest {
        enqueueProfile()

        repository(tokenProvider = { "test-id-token" }).getMe()

        val request = server.takeRequest()
        assertEquals("/api/me", request.url.encodedPath)
        assertEquals("Bearer test-id-token", request.headers["Authorization"])
    }

    @Test
    fun sendsNoAuthorizationHeaderWithoutAToken() = runTest {
        enqueueProfile()

        repository(tokenProvider = { null }).getMe()

        assertEquals(null, server.takeRequest().headers["Authorization"])
    }

    @Test
    fun sendsNoTokenToAnotherHost() = runTest {
        enqueueProfile()

        repository(apiHost = "api.example.invalid").getMe()

        assertEquals(null, server.takeRequest().headers["Authorization"])
    }

    @Test
    fun failsWhenTheIdTokenCannotBeRead() = runTest {
        val repository = repository(tokenProvider = { throw IOException("token refresh failed") })

        val result = repository.getMe()

        assertTrue(result.isFailure)
    }

    @Test
    fun returnsTheProfileFromApiMe() = runTest {
        enqueueProfile()

        val result = repository().getMe()

        assertEquals(UserProfile(email = "ana@example.com", displayName = "Ana"), result.getOrNull())
    }

    @Test
    fun failsWhenApiMeReturnsAnError() = runTest {
        server.enqueue(MockResponse.Builder().code(401).build())

        val result = repository().getMe()

        assertTrue(result.isFailure)
    }

    @Test
    fun failsWithoutNetwork() = runTest {
        val repository = repository()
        server.close()

        val result = repository.getMe()

        assertTrue(result.isFailure)
    }
}
