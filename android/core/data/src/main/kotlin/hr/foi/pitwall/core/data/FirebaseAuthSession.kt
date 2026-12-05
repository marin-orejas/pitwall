package hr.foi.pitwall.core.data

import com.google.android.gms.tasks.Tasks
import com.google.firebase.auth.FirebaseAuth
import hr.foi.pitwall.core.domain.AuthSession
import java.io.IOException
import java.io.InterruptedIOException
import java.util.concurrent.ExecutionException
import javax.inject.Inject

class FirebaseAuthSession @Inject constructor(
    private val auth: FirebaseAuth,
) : AuthSession, TokenProvider {
    override fun isSignedIn(): Boolean = auth.currentUser != null

    override fun signOut() = auth.signOut()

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
