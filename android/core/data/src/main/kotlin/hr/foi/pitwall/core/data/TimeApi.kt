package hr.foi.pitwall.core.data

import kotlinx.serialization.Serializable
import retrofit2.http.GET

interface TimeApi {
    @GET("api/time")
    suspend fun getTime(): ServerTimeResponse
}

@Serializable
data class ServerTimeResponse(
    val utcNow: String,
)
