package hr.foi.pitwall.core.data

import kotlinx.serialization.Serializable
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.POST
import retrofit2.http.Path

interface LeagueApi {
    @GET("api/leagues")
    suspend fun getLeagues(): List<LeagueResponse>

    @POST("api/leagues")
    suspend fun createLeague(@Body league: CreateLeagueRequest): LeagueResponse

    @POST("api/leagues/join")
    suspend fun joinLeague(@Body request: JoinLeagueRequest): LeagueResponse

    @GET("api/leagues/{id}/standings")
    suspend fun getStandings(@Path("id") leagueId: Int): LeagueStandingsResponse
}

@Serializable
data class CreateLeagueRequest(val name: String)

@Serializable
data class JoinLeagueRequest(val inviteCode: String)

@Serializable
data class LeagueResponse(
    val id: Int,
    val name: String,
    val inviteCode: String,
)

@Serializable
data class LeagueStandingsResponse(
    val leagueName: String,
    val hasScores: Boolean,
    val standings: List<StandingResponse>,
)

@Serializable
data class StandingResponse(
    val userId: Int,
    val displayName: String? = null,
    val position: Int,
    val points: Int,
    val isCurrentUser: Boolean,
)
