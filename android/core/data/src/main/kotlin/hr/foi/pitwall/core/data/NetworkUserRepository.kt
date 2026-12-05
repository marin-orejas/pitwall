package hr.foi.pitwall.core.data

import hr.foi.pitwall.core.domain.UserProfile
import hr.foi.pitwall.core.domain.UserRepository
import kotlinx.serialization.SerializationException
import retrofit2.HttpException
import java.io.IOException
import javax.inject.Inject

class NetworkUserRepository @Inject constructor(
    private val api: UserApi,
) : UserRepository {
    override suspend fun getMe(): Result<UserProfile> =
        try {
            val response = api.getMe()
            Result.success(UserProfile(email = response.email, displayName = response.displayName))
        } catch (e: IOException) {
            Result.failure(e)
        } catch (e: HttpException) {
            Result.failure(e)
        } catch (e: SerializationException) {
            Result.failure(e)
        }
}
