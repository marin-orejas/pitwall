package hr.foi.pitwall.auth.email

import com.google.firebase.FirebaseNetworkException
import com.google.firebase.auth.FirebaseAuthInvalidCredentialsException
import com.google.firebase.auth.FirebaseAuthInvalidUserException
import com.google.firebase.auth.FirebaseAuthUserCollisionException
import com.google.firebase.auth.FirebaseAuthWeakPasswordException
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class FirebaseErrorMappingTest {
    @Test
    fun returnsSuccessWhenNoErrorIsThrown() = runTest {
        val result = runAuth {}

        assertEquals(EmailAuthResult.Success, result)
    }

    @Test
    fun mapsWrongPasswordToInvalidCredentials() = runTest {
        val result = runAuth {
            throw FirebaseAuthInvalidCredentialsException("ERROR_INVALID_CREDENTIAL", "invalid credential")
        }

        assertEquals(EmailAuthResult.InvalidCredentials, result)
    }

    @Test
    fun mapsUnknownUserToInvalidCredentials() = runTest {
        val result = runAuth {
            throw FirebaseAuthInvalidUserException("ERROR_USER_NOT_FOUND", "no user")
        }

        assertEquals(EmailAuthResult.InvalidCredentials, result)
    }

    @Test
    fun mapsUserCollisionToEmailAlreadyInUse() = runTest {
        val result = runAuth {
            throw FirebaseAuthUserCollisionException("ERROR_EMAIL_ALREADY_IN_USE", "email in use")
        }

        assertEquals(EmailAuthResult.EmailAlreadyInUse, result)
    }

    @Test
    fun mapsWeakPassword() = runTest {
        val result = runAuth {
            throw FirebaseAuthWeakPasswordException("ERROR_WEAK_PASSWORD", "weak password", "too short")
        }

        assertEquals(EmailAuthResult.WeakPassword, result)
    }

    @Test
    fun mapsOtherFirebaseErrorsToFailed() = runTest {
        val result = runAuth {
            throw FirebaseNetworkException("network error")
        }

        assertEquals(EmailAuthResult.Failed, result)
    }
}
