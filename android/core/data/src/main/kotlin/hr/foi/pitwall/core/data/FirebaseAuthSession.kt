package hr.foi.pitwall.core.data

import android.util.Log
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.CredentialManager
import androidx.credentials.exceptions.ClearCredentialException
import com.google.android.gms.tasks.Tasks
import com.google.firebase.auth.FirebaseAuth
import hr.foi.pitwall.core.domain.AuthSession
import java.io.IOException
import java.io.InterruptedIOException
import java.util.concurrent.ExecutionException
import javax.inject.Inject

class FirebaseAuthSession @Inject constructor(
    private val auth: FirebaseAuth,
    private val credentialManager: CredentialManager,
) : AuthSession, TokenProvider {
    override fun isSignedIn(): Boolean = auth.currentUser != null

    override suspend fun signOut() {
        auth.signOut()
        try {
            credentialManager.clearCredentialState(ClearCredentialStateRequest())
        } catch (e: ClearCredentialException) {
            // The user is already signed out, so a device without a credential provider is not an error.
            Log.w("FirebaseAuthSession", "Credential state not cleared: ${e.type}")
        }
    }

    override fun idToken(): String? {
        val user = auth.currentUser ?: return null
        return try {
            Tasks.await(user.getIdToken(false)).token
        } catch (e: ExecutionException) {
            throw IOException(e.cause)
        } catch (e: InterruptedException) {
            Thread.currentThread().interrupt()
            throw InterruptedIOException()
        }
    }
}
