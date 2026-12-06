package hr.foi.pitwall.auth.google

import com.google.firebase.FirebaseNetworkException
import com.google.firebase.auth.FirebaseAuthInvalidCredentialsException
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class FirebaseGoogleErrorMappingTest {
    @Test
    fun succeedsWhenNoErrorIsThrown() = runTest {
        assertTrue(runGoogleAuth {})
    }

    @Test
    fun mapsFirebaseNetworkErrorToFailure() = runTest {
        assertFalse(runGoogleAuth { throw FirebaseNetworkException("network error") })
    }

    @Test
    fun mapsRejectedTokenToFailure() = runTest {
        assertFalse(
            runGoogleAuth {
                throw FirebaseAuthInvalidCredentialsException("ERROR_INVALID_CREDENTIAL", "invalid credential")
            },
        )
    }
}
