package hr.foi.pitwall.auth.email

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
class EmailSignInFormTest {
    @get:Rule
    val composeRule = createComposeRule()

    private val context = ApplicationProvider.getApplicationContext<Context>()

    private fun setForm(state: EmailSignInUiState, onSignIn: () -> Unit = {}, onRegister: () -> Unit = {}) {
        composeRule.setContent {
            EmailSignInForm(
                state = state,
                onEmailChange = {},
                onPasswordChange = {},
                onNameChange = {},
                onSignIn = onSignIn,
                onRegister = onRegister,
            )
        }
    }

    @Test
    fun showsFieldErrors() {
        setForm(
            EmailSignInUiState(
                emailError = R.string.email_auth_invalid_email,
                passwordError = R.string.email_auth_password_too_short,
                nameError = R.string.email_auth_name_blank,
            ),
        )

        composeRule.onNodeWithText(context.getString(R.string.email_auth_invalid_email)).assertIsDisplayed()
        composeRule.onNodeWithText(context.getString(R.string.email_auth_password_too_short)).assertIsDisplayed()
        composeRule.onNodeWithText(context.getString(R.string.email_auth_name_blank)).assertIsDisplayed()
    }

    @Test
    fun showsTheErrorMessage() {
        setForm(EmailSignInUiState(errorMessage = R.string.email_auth_account_exists))

        composeRule.onNodeWithText(context.getString(R.string.email_auth_account_exists)).assertIsDisplayed()
    }

    @Test
    fun reportsSignInAndRegisterClicks() {
        val clicks = mutableListOf<String>()
        setForm(EmailSignInUiState(), onSignIn = { clicks += "signIn" }, onRegister = { clicks += "register" })

        composeRule.onNodeWithText(context.getString(R.string.email_auth_sign_in)).performClick()
        composeRule.onNodeWithText(context.getString(R.string.email_auth_register)).performClick()

        assertEquals(listOf("signIn", "register"), clicks)
    }
}
