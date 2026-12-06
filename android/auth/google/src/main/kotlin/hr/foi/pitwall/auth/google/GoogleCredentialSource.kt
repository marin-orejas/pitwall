package hr.foi.pitwall.auth.google

import android.content.Context

internal sealed interface GoogleCredentialResult {
    data class Token(val idToken: String) : GoogleCredentialResult {
        override fun toString(): String = "Token(idToken=***)"
    }

    data object Cancelled : GoogleCredentialResult

    data object Failed : GoogleCredentialResult
}

internal interface GoogleCredentialSource {
    suspend fun getIdToken(activityContext: Context): GoogleCredentialResult
}
