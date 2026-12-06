package hr.foi.pitwall.auth.google

internal interface GoogleAuthClient {
    suspend fun signIn(idToken: String): Boolean
}
