package hr.foi.pitwall.core.data

import kotlinx.serialization.Serializable
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.POST

interface LeagueApi {
    @GET("api/leagues")
    suspend fun getLeagues(): List<LeagueResponse>

    @POST("api/leagues")
    suspend fun createLeague(@Body league: CreateLeagueRequest): LeagueResponse

    @POST("api/leagues/join")
    suspend fun joinLeague(@Body request: JoinLeagueRequest): LeagueResponse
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
