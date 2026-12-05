package hr.foi.pitwall.core.domain

interface AuthSession {
    fun isSignedIn(): Boolean

    fun signOut()
}
