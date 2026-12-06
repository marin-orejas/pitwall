package hr.foi.pitwall.auth.email

enum class EmailAuthResult {
    Success,
    InvalidCredentials,
    EmailAlreadyInUse,
    WeakPassword,
    Failed,
}

interface EmailAuthClient {
    suspend fun signIn(email: String, password: String): EmailAuthResult

    suspend fun register(email: String, password: String): EmailAuthResult
}
