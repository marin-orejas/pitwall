package hr.foi.pitwall.core.data

import kotlinx.coroutines.test.runTest
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import okhttp3.OkHttpClient
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import retrofit2.create
import java.io.IOException
import java.time.Instant

class NetworkServerClockTest {
    private var elapsedMillis = 5_000_000L
    private var serverTime = "2026-11-21T03:00:00+00:00"
    private var responseMillis = 0L
    private var failure: IOException? = null

    private val api = object : TimeApi {
        override suspend fun getTime(): ServerTimeResponse {
            failure?.let { throw it }
            elapsedMillis += responseMillis
            return ServerTimeResponse(serverTime)
        }
    }
    private val clock = NetworkServerClock(api) { elapsedMillis }

    @Test
    fun returnsTheServerTimeAfterSync() = runTest {
        val result = clock.sync()

        assertTrue(result.isSuccess)
        assertEquals(Instant.parse("2026-11-21T03:00:00Z"), clock.now())
    }

    @Test
    fun advancesWithTheTimeElapsedSinceSync() = runTest {
        clock.sync()

        elapsedMillis += 90_000

        assertEquals(Instant.parse("2026-11-21T03:01:30Z"), clock.now())
    }

    @Test
    fun countsHalfOfTheRoundTripAsDelay() = runTest {
        responseMillis = 2_000

        clock.sync()

        assertEquals(Instant.parse("2026-11-21T03:00:01Z"), clock.now())
    }

    @Test
    fun followsTheServerWhenItsTimeIsMoved() = runTest {
        clock.sync()
        serverTime = "2026-12-05T14:00:00+00:00"

        clock.sync()

        assertEquals(Instant.parse("2026-12-05T14:00:00Z"), clock.now())
    }

    @Test
    fun readsTheTimeEndpoint() = runTest {
        MockWebServer().use { server ->
            server.enqueue(
                MockResponse.Builder()
                    .code(200)
                    .addHeader("Content-Type", "application/json")
                    .body("""{"utcNow":"2026-11-21T03:00:00.1234567+00:00"}""")
                    .build(),
            )
            server.start()
            val retrofit = NetworkModule.createRetrofit(server.url("/").toString(), OkHttpClient())
            val networkClock = NetworkServerClock(retrofit.create<TimeApi>()) { 0 }

            networkClock.sync()

            assertEquals("/api/time", server.takeRequest().url.encodedPath)
            assertEquals(Instant.parse("2026-11-21T03:00:00.1234567Z"), networkClock.now())
        }
    }

    @Test
    fun failsWithoutNetwork() = runTest {
        failure = IOException()

        val result = clock.sync()

        assertTrue(result.isFailure)
    }

    @Test
    fun failsOnAMalformedTime() = runTest {
        serverTime = "21.11.2026."

        val result = clock.sync()

        assertTrue(result.isFailure)
    }
}
