package hr.foi.pitwall.core.data

import hr.foi.pitwall.core.domain.RaceStatus
import hr.foi.pitwall.core.domain.SessionType
import kotlinx.serialization.Serializable
import retrofit2.http.GET
import retrofit2.http.Path

interface RaceApi {
    @GET("api/races")
    suspend fun getRaces(): List<RaceSummaryResponse>

    @GET("api/races/{id}")
    suspend fun getRace(@Path("id") id: Int): RaceDetailResponse
}

@Serializable
data class RaceSummaryResponse(
    val id: Int,
    val round: Int,
    val name: String,
    val locality: String,
    val country: String,
    val raceStartsAt: String? = null,
    val status: RaceStatus,
)

@Serializable
data class RaceDetailResponse(
    val id: Int,
    val round: Int,
    val name: String,
    val circuitName: String,
    val locality: String,
    val country: String,
    val predictionLocksAt: String? = null,
    val hasResults: Boolean,
    val sessions: List<SessionResponse>,
)

@Serializable
data class SessionResponse(
    val type: SessionType,
    val startsAt: String,
)
