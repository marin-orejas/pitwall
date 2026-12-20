package hr.foi.pitwall.core.data

import hr.foi.pitwall.core.domain.League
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
    fun failsWhenTheNameIsRejected() = runTest {
        enqueue(400, """{"status":400}""")

        val result = repository().createLeague("")

        assertTrue(result.exceptionOrNull() is HttpException)
    }
}
