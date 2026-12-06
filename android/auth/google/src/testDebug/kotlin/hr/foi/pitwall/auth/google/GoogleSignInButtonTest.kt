package hr.foi.pitwall.auth.google

import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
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
class GoogleSignInButtonTest {
    @get:Rule
    val composeRule = createComposeRule()

    private val context = ApplicationProvider.getApplicationContext<Context>()

    @Test
    fun reportsClicks() {
        var clicks = 0
        composeRule.setContent { GoogleSignInButton(state = GoogleSignInUiState(), onClick = { clicks++ }) }

        composeRule.onNodeWithText(context.getString(R.string.google_auth_sign_in)).performClick()

        assertEquals(1, clicks)
    }

    @Test
    fun showsTheErrorMessage() {
        composeRule.setContent {
            GoogleSignInButton(state = GoogleSignInUiState(errorMessage = R.string.google_auth_failed), onClick = {})
        }

        composeRule.onNodeWithText(context.getString(R.string.google_auth_failed)).assertIsDisplayed()
    }

    @Test
    fun isDisabledWhileLoading() {
        composeRule.setContent { GoogleSignInButton(state = GoogleSignInUiState(isLoading = true), onClick = {}) }

        composeRule.onNodeWithText(context.getString(R.string.google_auth_sign_in)).assertIsNotEnabled()
    }
}
