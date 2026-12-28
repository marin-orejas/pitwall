package hr.foi.pitwall.core.domain

interface AuthSession {
    fun isSignedIn(): Boolean

    suspend fun signOut()
}
