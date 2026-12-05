package hr.foi.pitwall.core.data

import kotlinx.serialization.Serializable
import retrofit2.http.GET

interface UserApi {
    @GET("api/me")
    suspend fun getMe(): MeResponse
}

@Serializable
data class MeResponse(
    val email: String? = null,
    val displayName: String? = null,
)
