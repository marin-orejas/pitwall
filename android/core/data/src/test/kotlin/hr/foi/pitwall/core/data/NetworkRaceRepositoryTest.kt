package hr.foi.pitwall.core.data

import hr.foi.pitwall.core.domain.RaceSession
import hr.foi.pitwall.core.domain.RaceStatus
import hr.foi.pitwall.core.domain.RaceSummary
import hr.foi.pitwall.core.domain.SessionType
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
import java.time.Instant

class NetworkRaceRepositoryTest {
    private val server = MockWebServer()

    @Before
    fun startServer() {
        server.start()
    }

    @After
    fun stopServer() {
        server.close()
    }

    private fun repository(): NetworkRaceRepository {
        val client = OkHttpClient.Builder()
            .addInterceptor(AuthTokenInterceptor({ "test-id-token" }, server.hostName))
            .build()
        val retrofit = NetworkModule.createRetrofit(server.url("/").toString(), client)
        return NetworkRaceRepository(retrofit.create())
    }

    private fun enqueueJson(body: String) {
        server.enqueue(
            MockResponse.Builder()
                .code(200)
                .addHeader("Content-Type", "application/json")
                .body(body)
                .build(),
        )
    }

    @Test
    fun returnsTheSeasonCalendarWithTheIdToken() = runTest {
        enqueueJson(
            """[
              {"id":21,"season":2026,"round":21,"name":"Las Vegas Grand Prix","locality":"Las Vegas","country":"USA",
               "raceStartsAt":"2026-11-22T04:00:00+00:00","status":"Completed"},
              {"id":22,"season":2026,"round":22,"name":"Qatar Grand Prix","locality":"Lusail","country":"Qatar",
               "raceStartsAt":null,"status":"Upcoming"}
            ]""",
        )

        val result = repository().getRaces()

        val request = server.takeRequest()
        assertEquals("/api/races", request.url.encodedPath)
        assertEquals("Bearer test-id-token", request.headers["Authorization"])
        assertEquals(
            listOf(
                RaceSummary(21, 21, "Las Vegas Grand Prix", "Las Vegas", "USA", Instant.parse("2026-11-22T04:00:00Z"), RaceStatus.Completed),
                RaceSummary(22, 22, "Qatar Grand Prix", "Lusail", "Qatar", null, RaceStatus.Upcoming),
            ),
            result.getOrNull(),
        )
    }

    @Test
    fun returnsTheWeekendWithEverySession() = runTest {
        enqueueJson(
            """{"id":2,"season":2026,"round":2,"name":"Chinese Grand Prix","circuitName":"Shanghai International Circuit",
               "locality":"Shanghai","country":"China","status":"Upcoming",
               "predictionLocksAt":"2026-03-14T07:00:00+00:00","hasResults":true,"sessions":[
                 {"type":"SprintQualifying","startsAt":"2026-03-13T07:30:00+00:00"},
                 {"type":"Qualifying","startsAt":"2026-03-14T07:00:00+00:00"}]}""",
        )

        val weekend = repository().getRace(2).getOrThrow()

        assertEquals("/api/races/2", server.takeRequest().url.encodedPath)
        assertEquals("Shanghai International Circuit", weekend.circuitName)
        assertEquals(Instant.parse("2026-03-14T07:00:00Z"), weekend.predictionLocksAt)
        assertTrue(weekend.hasResults)
        assertEquals(
            listOf(
                RaceSession(SessionType.SprintQualifying, Instant.parse("2026-03-13T07:30:00Z")),
                RaceSession(SessionType.Qualifying, Instant.parse("2026-03-14T07:00:00Z")),
            ),
            weekend.sessions,
        )
    }

    @Test
    fun failsWhenTheRaceDoesNotExist() = runTest {
        server.enqueue(MockResponse.Builder().code(404).build())

        val result = repository().getRace(99)

        assertTrue(result.isFailure)
    }

    @Test
    fun failsOnAnUnknownStatus() = runTest {
        enqueueJson(
            """[{"id":1,"round":1,"name":"Australian Grand Prix","locality":"Melbourne","country":"Australia",
                 "raceStartsAt":null,"status":"Cancelled"}]""",
        )

        val result = repository().getRaces()

        assertTrue(result.isFailure)
    }

    @Test
    fun failsOnAMalformedTime() = runTest {
        enqueueJson(
            """[{"id":1,"round":1,"name":"Australian Grand Prix","locality":"Melbourne","country":"Australia",
                 "raceStartsAt":"8.3.2026.","status":"Upcoming"}]""",
        )

        val result = repository().getRaces()

        assertTrue(result.isFailure)
    }

    @Test
    fun failsWithoutNetwork() = runTest {
        val repository = repository()
        server.close()

        val result = repository.getRaces()

        assertTrue(result.isFailure)
    }
}
