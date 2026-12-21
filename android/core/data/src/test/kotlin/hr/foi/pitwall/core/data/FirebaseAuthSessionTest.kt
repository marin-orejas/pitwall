package hr.foi.pitwall.core.data

import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.CredentialManager
import androidx.credentials.exceptions.ClearCredentialException
import androidx.credentials.exceptions.ClearCredentialUnknownException
import com.google.firebase.FirebaseApp
import com.google.firebase.FirebaseOptions
import com.google.firebase.auth.FirebaseAuth
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

@RunWith(RobolectricTestRunner::class)
class FirebaseAuthSessionTest {
    private val context = RuntimeEnvironment.getApplication()
    private val firebaseApp = FirebaseApp.initializeApp(
        context,
        FirebaseOptions.Builder().setApplicationId("1:1:android:1").setApiKey("test").build(),
        "test",
    )
    private val auth = FirebaseAuth.getInstance(firebaseApp)

    @After
    fun deleteFirebaseApp() = firebaseApp.delete()

    private class FakeCredentialManager(
        delegate: CredentialManager,
        private val failure: ClearCredentialException? = null,
    ) : CredentialManager by delegate {
        var isCleared = false

        override suspend fun clearCredentialState(request: ClearCredentialStateRequest) {
            failure?.let { throw it }
            isCleared = true
        }
    }

    @Test
    fun clearsTheCredentialStateOnSignOut() = runTest {
        val credentialManager = FakeCredentialManager(CredentialManager.create(context))
        val session = FirebaseAuthSession(auth, credentialManager)

        session.signOut()

        assertTrue(credentialManager.isCleared)
        assertFalse(session.isSignedIn())
    }

    @Test
    fun signsOutWhenTheCredentialStateCannotBeCleared() = runTest {
        val credentialManager =
            FakeCredentialManager(CredentialManager.create(context), ClearCredentialUnknownException())
        val session = FirebaseAuthSession(auth, credentialManager)

        session.signOut()

        assertFalse(session.isSignedIn())
    }
}
