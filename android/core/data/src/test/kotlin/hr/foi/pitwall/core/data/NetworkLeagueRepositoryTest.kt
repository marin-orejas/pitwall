package hr.foi.pitwall.core.data

import hr.foi.pitwall.core.domain.AlreadyMemberException
import hr.foi.pitwall.core.domain.Driver
import hr.foi.pitwall.core.domain.League
import hr.foi.pitwall.core.domain.LeagueNotFoundException
import hr.foi.pitwall.core.domain.LeagueRace
import hr.foi.pitwall.core.domain.LeagueRaceStatus
import hr.foi.pitwall.core.domain.LeagueStandings
import hr.foi.pitwall.core.domain.MemberPicks
import hr.foi.pitwall.core.domain.MemberRace
import hr.foi.pitwall.core.domain.Standing
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import okhttp3.OkHttpClient
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import retrofit2.HttpException
import retrofit2.create

class NetworkLeagueRepositoryTest {
    private val server = MockWebServer()

    @Before
    fun startServer() {
        server.start()
    }

    @After
    fun stopServer() {
        server.close()
    }

    private fun repository(): NetworkLeagueRepository {
        val retrofit = NetworkModule.createRetrofit(server.url("/").toString(), OkHttpClient())
        return NetworkLeagueRepository(retrofit.create())
    }

    private fun enqueue(code: Int, body: String) {
        server.enqueue(
            MockResponse.Builder()
                .code(code)
                .addHeader("Content-Type", "application/json")
                .body(body)
                .build(),
        )
    }

    @Test
    fun returnsTheLeagues() = runTest {
        enqueue(200, """[{"id":3,"name":"Ured","inviteCode":"ABCD2345"}]""")

        val result = repository().getLeagues()

        assertEquals("/api/leagues", server.takeRequest().url.encodedPath)
        assertEquals(listOf(League(3, "Ured", "ABCD2345")), result.getOrThrow())
    }

    @Test
    fun createsALeague() = runTest {
        enqueue(201, """{"id":3,"name":"Ured","inviteCode":"ABCD2345"}""")

        val result = repository().createLeague("Ured")

        val request = server.takeRequest()
        assertEquals("POST", request.method)
        assertEquals("/api/leagues", request.url.encodedPath)
        assertEquals(
            Json.parseToJsonElement("""{"name":"Ured"}"""),
            Json.parseToJsonElement(request.body?.utf8().orEmpty()),
        )
        assertEquals(League(3, "Ured", "ABCD2345"), result.getOrThrow())
    }

    @Test
    fun joinsALeague() = runTest {
        enqueue(200, """{"id":3,"name":"Ured","inviteCode":"ABCD2345"}""")

        val result = repository().joinLeague("ABCD2345")

        val request = server.takeRequest()
        assertEquals("POST", request.method)
        assertEquals("/api/leagues/join", request.url.encodedPath)
        assertEquals(
            Json.parseToJsonElement("""{"inviteCode":"ABCD2345"}"""),
            Json.parseToJsonElement(request.body?.utf8().orEmpty()),
        )
        assertEquals(League(3, "Ured", "ABCD2345"), result.getOrThrow())
    }

    @Test
    fun reportsAnUnknownInviteCode() = runTest {
        enqueue(404, """{"status":404}""")

        val result = repository().joinLeague("ABCD2345")

        assertTrue(result.exceptionOrNull() is LeagueNotFoundException)
    }

    @Test
    fun reportsThatTheUserIsAlreadyAMember() = runTest {
        enqueue(409, """{"status":409}""")

        val result = repository().joinLeague("ABCD2345")

        assertTrue(result.exceptionOrNull() is AlreadyMemberException)
    }

    @Test
    fun keepsOtherJoinErrors() = runTest {
        enqueue(429, "")

        val result = repository().joinLeague("ABCD2345")

        assertTrue(result.exceptionOrNull() is HttpException)
    }

    @Test
    fun returnsTheStandings() = runTest {
        enqueue(
            200,
            """
            {"leagueName":"Ured","hasScores":true,"standings":[
              {"userId":7,"displayName":"Ana","position":1,"points":25,"isCurrentUser":false},
              {"userId":4,"displayName":null,"position":2,"points":8,"isCurrentUser":true}]}
            """,
        )

        val result = repository().getStandings(3)

        assertEquals("/api/leagues/3/standings", server.takeRequest().url.encodedPath)
        assertEquals(
            LeagueStandings(
                leagueName = "Ured",
                hasScores = true,
                standings = listOf(
                    Standing(userId = 7, displayName = "Ana", position = 1, points = 25, isCurrentUser = false),
                    Standing(userId = 4, displayName = null, position = 2, points = 8, isCurrentUser = true),
                ),
            ),
            result.getOrThrow(),
        )
    }

    @Test
    fun failsToReturnTheStandingsOfAnotherLeague() = runTest {
        enqueue(403, """{"status":403}""")

        val result = repository().getStandings(3)

        assertTrue(result.exceptionOrNull() is HttpException)
    }

    @Test
    fun returnsTheRaceWithMemberPredictionsAndPoints() = runTest {
        enqueue(
            200,
            """
            {"raceName":"Las Vegas Grand Prix","status":"Scored","members":[
              {"userId":7,"displayName":"Ana","isCurrentUser":false,"hasPrediction":true,"points":8,"picks":{
                "pole":{"id":1,"givenName":"Lando","familyName":"Norris"},
                "first":{"id":2,"givenName":"Max","familyName":"Verstappen"},
                "second":{"id":1,"givenName":"Lando","familyName":"Norris"},
                "third":{"id":3,"givenName":"George","familyName":"Russell"},
                "fastestLap":{"id":2,"givenName":"Max","familyName":"Verstappen"}}},
              {"userId":4,"displayName":null,"isCurrentUser":true,"hasPrediction":false,"points":0,"picks":null}]}
            """,
        )

        val result = repository().getRace(leagueId = 3, raceId = 21)

        assertEquals("/api/leagues/3/races/21", server.takeRequest().url.encodedPath)
        val norris = Driver(1, "Lando", "Norris")
        val verstappen = Driver(2, "Max", "Verstappen")
        assertEquals(
            LeagueRace(
                raceName = "Las Vegas Grand Prix",
                status = LeagueRaceStatus.Scored,
                members = listOf(
                    MemberRace(
                        userId = 7,
                        displayName = "Ana",
                        isCurrentUser = false,
                        hasPrediction = true,
                        picks = MemberPicks(
                            pole = norris,
                            first = verstappen,
                            second = norris,
                            third = Driver(3, "George", "Russell"),
                            fastestLap = verstappen,
                        ),
                        points = 8,
                    ),
                    MemberRace(
                        userId = 4,
                        displayName = null,
                        isCurrentUser = true,
                        hasPrediction = false,
                        picks = null,
                        points = 0,
                    ),
                ),
            ),
            result.getOrThrow(),
        )
    }

    @Test
    fun returnsWhoHasPredictedBeforeTheLock() = runTest {
        enqueue(
            200,
            """
            {"raceName":"Las Vegas Grand Prix","status":"Open","members":[
              {"userId":7,"displayName":"Ana","isCurrentUser":false,"hasPrediction":true,"picks":null,"points":null}]}
            """,
        )

        val race = repository().getRace(leagueId = 3, raceId = 21).getOrThrow()

        assertEquals(LeagueRaceStatus.Open, race.status)
        assertEquals(
            listOf(MemberRace(7, "Ana", isCurrentUser = false, hasPrediction = true, picks = null, points = null)),
            race.members,
        )
    }

    @Test
    fun failsWhenTheNameIsRejected() = runTest {
        enqueue(400, """{"status":400}""")

        val result = repository().createLeague("")

        assertTrue(result.exceptionOrNull() is HttpException)
    }
}
