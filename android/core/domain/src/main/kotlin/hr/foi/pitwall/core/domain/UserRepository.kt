package hr.foi.pitwall.core.domain

interface UserRepository {
    suspend fun getMe(): Result<UserProfile>
}
