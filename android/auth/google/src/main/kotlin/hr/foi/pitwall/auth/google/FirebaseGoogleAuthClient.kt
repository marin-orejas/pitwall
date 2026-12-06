package hr.foi.pitwall.auth.google

import com.google.firebase.FirebaseException
import com.google.firebase.auth.FirebaseAuth
import kotlinx.coroutines.tasks.await
import javax.inject.Inject
import com.google.firebase.auth.GoogleAuthProvider as FirebaseGoogleAuthProvider

internal class FirebaseGoogleAuthClient @Inject constructor(
    private val auth: FirebaseAuth,
) : GoogleAuthClient {
    override suspend fun signIn(idToken: String): Boolean = runGoogleAuth {
        auth.signInWithCredential(FirebaseGoogleAuthProvider.getCredential(idToken, null)).await()
    }
}

internal suspend fun runGoogleAuth(request: suspend () -> Unit): Boolean =
    try {
        request()
        true
    } catch (e: FirebaseException) {
        false
    }
