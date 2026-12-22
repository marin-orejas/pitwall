package hr.foi.pitwall.auth.email

import android.content.Context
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
class EmailSignInRouteTest {
    @get:Rule
    val composeRule = createComposeRule()

    private val context = ApplicationProvider.getApplicationContext<Context>()

    private class FakeEmailAuthClient(private val result: EmailAuthResult) : EmailAuthClient {
        override suspend fun signIn(email: String, password: String): EmailAuthResult = result

        override suspend fun register(name: String, email: String, password: String): EmailAuthResult = result
    }

    private fun signInWith(result: EmailAuthResult): Int {
        val viewModel = EmailSignInViewModel(FakeEmailAuthClient(result))
        viewModel.onEmailChange("ana@example.com")
        viewModel.onPasswordChange("tajna123")
        var signedInCount = 0
        composeRule.setContent {
            EmailSignInRoute(onSignedIn = { signedInCount++ }, viewModel = viewModel)
        }

        composeRule.onNodeWithText(context.getString(R.string.email_auth_sign_in)).performClick()
        composeRule.waitForIdle()

        return signedInCount
    }

    @Test
    fun reportsSignInOnceAfterSuccess() {
        val signedInCount = signInWith(EmailAuthResult.Success)

        assertEquals(1, signedInCount)
    }

    @Test
    fun doesNotReportSignInAfterWrongPassword() {
        val signedInCount = signInWith(EmailAuthResult.InvalidCredentials)

        assertEquals(0, signedInCount)
    }
}
