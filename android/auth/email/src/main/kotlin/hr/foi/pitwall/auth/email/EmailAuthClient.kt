package hr.foi.pitwall.auth.email

internal enum class EmailAuthResult {
    Success,
    InvalidCredentials,
    EmailAlreadyInUse,
    WeakPassword,
    Failed,
}

internal interface EmailAuthClient {
    suspend fun signIn(email: String, password: String): EmailAuthResult

    suspend fun register(name: String, email: String, password: String): EmailAuthResult
}
