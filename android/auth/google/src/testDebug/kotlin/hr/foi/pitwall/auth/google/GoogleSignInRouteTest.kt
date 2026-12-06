package hr.foi.pitwall.auth.google

import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class GoogleSignInRouteTest {
    @get:Rule
    val composeRule = createComposeRule()

    private val context = ApplicationProvider.getApplicationContext<Context>()

    private class FakeGoogleCredentialSource(private val result: GoogleCredentialResult) : GoogleCredentialSource {
        override suspend fun getIdToken(activityContext: Context): GoogleCredentialResult = result
    }

    private class FakeGoogleAuthClient(private val succeeds: Boolean) : GoogleAuthClient {
        override suspend fun signIn(idToken: String): Boolean = succeeds
    }

    private fun clickSignIn(credential: GoogleCredentialResult, firebaseSucceeds: Boolean = true): Int {
        val viewModel = GoogleSignInViewModel(FakeGoogleAuthClient(firebaseSucceeds))
        var signedInCount = 0
        composeRule.setContent {
            GoogleSignInRoute(
                credentialSource = FakeGoogleCredentialSource(credential),
                onSignedIn = { signedInCount++ },
                viewModel = viewModel,
            )
        }

        composeRule.onNodeWithText(context.getString(R.string.google_auth_sign_in)).performClick()
        composeRule.waitForIdle()

        return signedInCount
    }

    @Test
    fun reportsSignInOnceAfterSuccess() {
        val signedInCount = clickSignIn(GoogleCredentialResult.Token("id-token-ana"))

        assertEquals(1, signedInCount)
    }

    @Test
    fun showsNoErrorAfterCancel() {
        val signedInCount = clickSignIn(GoogleCredentialResult.Cancelled)

        assertEquals(0, signedInCount)
        composeRule.onNodeWithText(context.getString(R.string.google_auth_failed)).assertDoesNotExist()
        composeRule.onNodeWithText(context.getString(R.string.google_auth_sign_in)).assertIsDisplayed()
    }

    @Test
    fun showsErrorAfterFailure() {
        val signedInCount = clickSignIn(GoogleCredentialResult.Failed)

        assertEquals(0, signedInCount)
        composeRule.onNodeWithText(context.getString(R.string.google_auth_failed)).assertIsDisplayed()
    }

    @Test
    fun showsErrorWhenFirebaseRejectsTheToken() {
        val signedInCount = clickSignIn(GoogleCredentialResult.Token("id-token-ana"), firebaseSucceeds = false)

        assertEquals(0, signedInCount)
        composeRule.onNodeWithText(context.getString(R.string.google_auth_failed)).assertIsDisplayed()
    }
}
