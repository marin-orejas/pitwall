package hr.foi.pitwall.core.data

import hr.foi.pitwall.core.domain.Driver
import hr.foi.pitwall.core.domain.Prediction
import hr.foi.pitwall.core.domain.PredictionLockedException
import hr.foi.pitwall.core.domain.PredictionResult
import hr.foi.pitwall.core.domain.RuleScore
import hr.foi.pitwall.core.domain.ScoringRule
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import okhttp3.OkHttpClient
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import retrofit2.HttpException
import retrofit2.create

class NetworkPredictionRepositoryTest {
    private val server = MockWebServer()

    private val prediction = Prediction(
        poleDriverId = 1,
        firstDriverId = 2,
        secondDriverId = 3,
        thirdDriverId = 4,
        fastestLapDriverId = 5,
    )
    private val predictionJson =
        """{"poleDriverId":1,"firstDriverId":2,"secondDriverId":3,"thirdDriverId":4,"fastestLapDriverId":5}"""

    @Before
    fun startServer() {
        server.start()
    }

    @After
    fun stopServer() {
        server.close()
    }

    private fun repository(): NetworkPredictionRepository {
        val retrofit = NetworkModule.createRetrofit(server.url("/").toString(), OkHttpClient())
        return NetworkPredictionRepository(retrofit.create())
    }

    private fun enqueue(code: Int, body: String = "") {
        server.enqueue(
            MockResponse.Builder()
                .code(code)
                .addHeader("Content-Type", "application/json")
                .body(body)
                .build(),
        )
    }

    private fun enqueueNoContent() {
        server.enqueue(MockResponse.Builder().code(204).build())
    }

    @Test
    fun returnsTheDrivers() = runTest {
        enqueue(200, """[{"id":7,"givenName":"Max","familyName":"Verstappen"}]""")

        val result = repository().getDrivers()

        assertEquals("/api/drivers", server.takeRequest().url.encodedPath)
        assertEquals(listOf(Driver(7, "Max", "Verstappen")), result.getOrThrow())
    }

    @Test
    fun returnsTheSavedPrediction() = runTest {
        enqueue(200, predictionJson)

        val result = repository().getPrediction(21)

        assertEquals("/api/races/21/prediction", server.takeRequest().url.encodedPath)
        assertEquals(prediction, result.getOrThrow())
    }

    @Test
    fun returnsTheResultAndPointsOfAScoredRace() = runTest {
        enqueue(
            200,
            """
            {"poleDriverId":1,"firstDriverId":2,"secondDriverId":3,"thirdDriverId":4,"fastestLapDriverId":5,"result":{
              "pole":{"id":1,"givenName":"Lando","familyName":"Norris"},
              "podium":[{"id":2,"givenName":"Max","familyName":"Verstappen"}],
              "fastestLap":null,
              "points":8,
              "scores":[{"rule":"Pole","points":3},{"rule":"PodiumPosition","points":5}]}}
            """,
        )

        val result = repository().getPrediction(21)

        assertEquals(
            prediction.copy(
                result = PredictionResult(
                    pole = Driver(1, "Lando", "Norris"),
                    podium = listOf(Driver(2, "Max", "Verstappen")),
                    fastestLap = null,
                    points = 8,
                    scores = listOf(RuleScore(ScoringRule.Pole, 3), RuleScore(ScoringRule.PodiumPosition, 5)),
                ),
            ),
            result.getOrThrow(),
        )
    }

    @Test
    fun returnsNoPredictionWhenNothingIsSaved() = runTest {
        enqueueNoContent()

        val result = repository().getPrediction(21)

        assertTrue(result.isSuccess)
        assertNull(result.getOrThrow())
    }

    @Test
    fun failsWhenTheRaceIsNotFound() = runTest {
        enqueue(404, """{"status":404}""")

        val result = repository().getPrediction(999)

        assertTrue(result.exceptionOrNull() is HttpException)
    }

    @Test
    fun sendsThePrediction() = runTest {
        enqueueNoContent()

        val result = repository().savePrediction(21, prediction)

        val request = server.takeRequest()
        assertEquals("PUT", request.method)
        assertEquals("/api/races/21/prediction", request.url.encodedPath)
        assertEquals(Json.parseToJsonElement(predictionJson), Json.parseToJsonElement(request.body?.utf8().orEmpty()))
        assertTrue(result.isSuccess)
    }

    @Test
    fun failsWhenThePredictionIsRejected() = runTest {
        enqueue(400, """{"status":400}""")

        val result = repository().savePrediction(21, prediction)

        assertTrue(result.exceptionOrNull() is HttpException)
    }

    @Test
    fun failsAsLockedOnConflict() = runTest {
        enqueue(409, """{"status":409}""")

        val result = repository().savePrediction(21, prediction)

        assertTrue(result.exceptionOrNull() is PredictionLockedException)
    }
}
