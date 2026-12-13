package hr.foi.pitwall.core.data

import hr.foi.pitwall.core.domain.UserProfile
import hr.foi.pitwall.core.domain.UserRepository
import javax.inject.Inject

class NetworkUserRepository @Inject constructor(
    private val api: UserApi,
) : UserRepository {
    override suspend fun getMe(): Result<UserProfile> = apiResult {
        val response = api.getMe()
        UserProfile(email = response.email, displayName = response.displayName)
    }
}
