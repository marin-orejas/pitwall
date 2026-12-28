package hr.foi.pitwall.core.data

import hr.foi.pitwall.core.domain.Driver
import hr.foi.pitwall.core.domain.ScoringRule
import kotlinx.serialization.Serializable
import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.PUT
import retrofit2.http.Path

interface PredictionApi {
    @GET("api/drivers")
    suspend fun getDrivers(): List<DriverResponse>

    @GET("api/races/{id}/prediction")
    suspend fun getPrediction(@Path("id") raceId: Int): Response<PredictionDto>

    @PUT("api/races/{id}/prediction")
    suspend fun savePrediction(@Path("id") raceId: Int, @Body prediction: PredictionDto)
}

@Serializable
data class DriverResponse(
    val id: Int,
    val givenName: String,
    val familyName: String,
)

@Serializable
data class PredictionDto(
    val poleDriverId: Int,
    val firstDriverId: Int,
    val secondDriverId: Int,
    val thirdDriverId: Int,
    val fastestLapDriverId: Int,
    val result: PredictionResultResponse? = null,
)

@Serializable
data class PredictionResultResponse(
    val pole: DriverResponse,
    val podium: List<DriverResponse>,
    val fastestLap: DriverResponse? = null,
    val points: Int,
    val scores: List<RuleScoreResponse>,
)

@Serializable
data class RuleScoreResponse(
    val rule: ScoringRule,
    val points: Int,
)

internal fun DriverResponse.toDriver() = Driver(id = id, givenName = givenName, familyName = familyName)
