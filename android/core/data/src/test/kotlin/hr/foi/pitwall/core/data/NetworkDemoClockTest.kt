package hr.foi.pitwall.core.data

import kotlinx.coroutines.test.runTest
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import okhttp3.OkHttpClient
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import retrofit2.create
import java.time.Instant

class NetworkDemoClockTest {
    private val server = MockWebServer()

    @Before
    fun startServer() {
        server.start()
    }

    @After
    fun stopServer() {
        server.close()
    }

    private fun demoClock(): NetworkDemoClock {
        val client = OkHttpClient.Builder()
            .addInterceptor(AuthTokenInterceptor({ "test-id-token" }, server.hostName))
            .build()
        return NetworkDemoClock(NetworkModule.createRetrofit(server.url("/").toString(), client).create())
    }

    private fun enqueueTime(utcNow: String) {
        server.enqueue(
            MockResponse.Builder()
                .code(200)
                .addHeader("Content-Type", "application/json")
                .body("""{"utcNow":"$utcNow"}""")
                .build(),
        )
    }

    @Test
    fun returnsTheSimulatedTimeWithTheIdToken() = runTest {
        enqueueTime("2026-11-20T12:00:00.1234567+00:00")

        val result = demoClock().getTime()

        val request = server.takeRequest()
        assertEquals("GET", request.method)
        assertEquals("/api/dev/clock", request.url.encodedPath)
        assertEquals("Bearer test-id-token", request.headers["Authorization"])
        assertEquals(Instant.parse("2026-11-20T12:00:00.1234567Z"), result.getOrThrow())
    }

    @Test
    fun hasNoTimeWhenTheServerIsNotInDemo() = runTest {
        server.enqueue(MockResponse.Builder().code(404).build())

        val result = demoClock().getTime()

        assertTrue(result.isSuccess)
        assertNull(result.getOrThrow())
    }

    @Test
    fun hasNoTimeWhenTheUserMayNotMoveTheClock() = runTest {
        server.enqueue(MockResponse.Builder().code(403).build())

        val result = demoClock().getTime()

        assertTrue(result.isSuccess)
        assertNull(result.getOrThrow())
    }

    @Test
    fun failsWhenTheServerFails() = runTest {
        server.enqueue(MockResponse.Builder().code(500).build())

        val result = demoClock().getTime()

        assertTrue(result.isFailure)
    }

    @Test
    fun sendsTheNewTimeAndReturnsTheTimeOfTheServer() = runTest {
        enqueueTime("2026-11-21T04:01:00.5+00:00")

        val result = demoClock().moveTo(Instant.parse("2026-11-21T04:01:00Z"))

        val request = server.takeRequest()
        assertEquals("POST", request.method)
        assertEquals("/api/dev/clock", request.url.encodedPath)
        assertEquals("""{"utcNow":"2026-11-21T04:01:00Z"}""", request.body?.utf8())
        assertEquals(Instant.parse("2026-11-21T04:01:00.5Z"), result.getOrThrow())
    }

    @Test
    fun failsToMoveWhenTheServerRejectsTheTime() = runTest {
        server.enqueue(MockResponse.Builder().code(400).build())

        val result = demoClock().moveTo(Instant.parse("2026-11-21T04:01:00Z"))

        assertTrue(result.isFailure)
    }

    @Test
    fun failsToMoveWithoutNetwork() = runTest {
        val demoClock = demoClock()
        server.close()

        val result = demoClock.moveTo(Instant.parse("2026-11-21T04:01:00Z"))

        assertTrue(result.isFailure)
    }
}
