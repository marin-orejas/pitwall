package hr.foi.pitwall.auth.email

import com.google.firebase.FirebaseException
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseAuthInvalidCredentialsException
import com.google.firebase.auth.FirebaseAuthInvalidUserException
import com.google.firebase.auth.FirebaseAuthUserCollisionException
import com.google.firebase.auth.FirebaseAuthWeakPasswordException
import com.google.firebase.auth.userProfileChangeRequest
import kotlinx.coroutines.tasks.await
import javax.inject.Inject

internal class FirebaseEmailAuthClient @Inject constructor(
    private val auth: FirebaseAuth,
) : EmailAuthClient {
    override suspend fun signIn(email: String, password: String): EmailAuthResult =
        runAuth { auth.signInWithEmailAndPassword(email, password).await() }

    override suspend fun register(name: String, email: String, password: String): EmailAuthResult =
        runAuth {
            val user = auth.createUserWithEmailAndPassword(email, password).await().user
            user?.updateProfile(userProfileChangeRequest { displayName = name })?.await()
            user?.getIdToken(true)?.await()
        }
}

internal suspend fun runAuth(request: suspend () -> Unit): EmailAuthResult =
    try {
        request()
        EmailAuthResult.Success
    } catch (e: FirebaseAuthUserCollisionException) {
        EmailAuthResult.EmailAlreadyInUse
    } catch (e: FirebaseAuthWeakPasswordException) {
        EmailAuthResult.WeakPassword
    } catch (e: FirebaseAuthInvalidCredentialsException) {
        EmailAuthResult.InvalidCredentials
    } catch (e: FirebaseAuthInvalidUserException) {
        EmailAuthResult.InvalidCredentials
    } catch (e: FirebaseException) {
        EmailAuthResult.Failed
    }
