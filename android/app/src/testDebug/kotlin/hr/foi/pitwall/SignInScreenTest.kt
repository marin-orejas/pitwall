package hr.foi.pitwall

import android.content.Context
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import hr.foi.pitwall.core.auth.AuthProvider
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class SignInScreenTest {
    @get:Rule
    val composeRule = createComposeRule()

    private class FakeAuthProvider(private val label: String) : AuthProvider {
        @Composable
        override fun Content(onSignedIn: () -> Unit, modifier: Modifier) {
            Button(onClick = onSignedIn, modifier = modifier) {
                Text(label)
            }
        }
    }

    @Test
    fun showsEveryAuthProvider() {
        val providers = setOf(FakeAuthProvider("E-mail"), FakeAuthProvider("Google"), FakeAuthProvider("Probe"))

        composeRule.setContent {
            SignInScreen(authProviders = providers, errorMessage = null, onSignedIn = {})
        }

        composeRule.onNodeWithText("E-mail").assertIsDisplayed()
        composeRule.onNodeWithText("Google").assertIsDisplayed()
        composeRule.onNodeWithText("Probe").assertIsDisplayed()
    }

    @Test
    fun reportsTheSignInOfAProvider() {
        var signedIn = false

        composeRule.setContent {
            SignInScreen(
                authProviders = setOf(FakeAuthProvider("E-mail")),
                errorMessage = null,
                onSignedIn = { signedIn = true },
            )
        }
        composeRule.onNodeWithText("E-mail").performClick()

        assertTrue(signedIn)
    }

    @Test
    fun showsTheErrorMessage() {
        val context = ApplicationProvider.getApplicationContext<Context>()

        composeRule.setContent {
            SignInScreen(
                authProviders = setOf(FakeAuthProvider("E-mail")),
                errorMessage = R.string.sign_in_failed,
                onSignedIn = {},
            )
        }

        composeRule.onNodeWithText(context.getString(R.string.sign_in_failed)).assertIsDisplayed()
    }
}
