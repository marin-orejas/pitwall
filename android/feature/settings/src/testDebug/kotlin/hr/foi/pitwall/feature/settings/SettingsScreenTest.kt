package hr.foi.pitwall.feature.settings

import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import hr.foi.pitwall.core.domain.ReminderOffset
import hr.foi.pitwall.core.domain.ReminderSettings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class SettingsScreenTest {
    @get:Rule
    val composeRule = createComposeRule()

    private val context = ApplicationProvider.getApplicationContext<Context>()
    private var remindersChange: Boolean? = null
    private var selectedOffset: ReminderOffset? = null
    private var isSignedOut = false

    private fun setScreen(state: SettingsUiState) = composeRule.setContent {
        SettingsScreen(
            uiState = state,
            onRemindersChange = { remindersChange = it },
            onOffsetSelect = { selectedOffset = it },
            onRetry = {},
            onSignOut = { isSignedOut = true },
        )
    }

    private fun onText(id: Int) = composeRule.onNodeWithText(context.getString(id))

    @Test
    fun turnsTheRemindersOn() {
        setScreen(SettingsUiState.Success(ReminderSettings()))
        onText(R.string.settings_reminders).assertIsOff()

        onText(R.string.settings_reminders).performClick()

        assertEquals(true, remindersChange)
    }

    @Test
    fun showsTheSavedOffsetAndSelectsAnother() {
        setScreen(SettingsUiState.Success(ReminderSettings(isEnabled = true, offset = ReminderOffset.OneDay)))
        onText(R.string.settings_offset_one_day).assertIsSelected()

        onText(R.string.settings_offset_one_hour).performClick()

        assertEquals(ReminderOffset.OneHour, selectedOffset)
    }

    @Test
    fun explainsWhyTheRemindersStayOffWithoutThePermission() {
        setScreen(SettingsUiState.Success(ReminderSettings(), isPermissionDenied = true))

        onText(R.string.settings_permission_denied).assertIsDisplayed()
        onText(R.string.settings_reminders).assertIsOff()
    }

    @Test
    fun signsOut() {
        setScreen(SettingsUiState.Success(ReminderSettings()))

        onText(R.string.settings_sign_out).performClick()

        assertTrue(isSignedOut)
    }
}
