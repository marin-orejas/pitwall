package hr.foi.pitwall.core.data

import kotlinx.serialization.Serializable
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.POST

interface DevClockApi {
    @GET("api/dev/clock")
    suspend fun getClock(): ServerTimeResponse

    @POST("api/dev/clock")
    suspend fun moveClock(@Body request: ClockRequest): ServerTimeResponse
}

@Serializable
data class ClockRequest(
    val utcNow: String,
)
