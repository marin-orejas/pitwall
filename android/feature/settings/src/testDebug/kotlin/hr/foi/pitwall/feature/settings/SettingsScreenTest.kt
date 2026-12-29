package hr.foi.pitwall.feature.settings

import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ApplicationProvider
import hr.foi.pitwall.core.domain.ReminderOffset
import hr.foi.pitwall.core.domain.ReminderSettings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.time.Instant
import java.time.ZoneId

@RunWith(RobolectricTestRunner::class)
class SettingsScreenTest {
    @get:Rule
    val composeRule = createComposeRule()

    private val serverTime = Instant.parse("2026-11-21T03:00:00Z")
    private val context =ApplicationProvider.getApplicationContext<Context>()
    private var remindersChange: Boolean? = null
    private var selectedOffset: ReminderOffset? = null
    private var selectedMoment: DemoMoment? = null
    private var isSignedOut = false

    private fun setScreen(
        state: SettingsUiState,
        demoClock: DemoClockUiState = DemoClockUiState.Hidden,
    ) = composeRule.setContent {
        SettingsScreen(
            uiState = state,
            demoClock = demoClock,
            zone = ZoneId.of("Europe/Zagreb"),
            onRemindersChange = { remindersChange = it },
            onOffsetSelect = { selectedOffset = it },
            onDemoMomentSelect = { selectedMoment = it },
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

    @Test
    fun showsTheServerTimeInTheLocalZone() {
        setScreen(SettingsUiState.Success(ReminderSettings()), DemoClockUiState.Visible(serverTime))

        onText(R.string.settings_demo_clock).performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("subota 21.11. 04:00").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun hidesTheDemoClockOutsideDemo() {
        setScreen(SettingsUiState.Success(ReminderSettings()), DemoClockUiState.Hidden)

        onText(R.string.settings_demo_clock).assertDoesNotExist()
    }

    @Test
    fun selectsEachDemoMoment() {
        setScreen(SettingsUiState.Success(ReminderSettings()), DemoClockUiState.Visible(serverTime))

        mapOf(
            R.string.settings_demo_before_qualifying to DemoMoment.BeforeQualifying,
            R.string.settings_demo_locked to DemoMoment.Locked,
            R.string.settings_demo_after_race to DemoMoment.AfterRace,
        ).forEach { (label, moment) ->
            onText(label).performScrollTo().performClick()

            assertEquals(moment, selectedMoment)
        }
    }

    @Test
    fun disablesTheDemoMomentsDuringAMove() {
        setScreen(SettingsUiState.Success(ReminderSettings()), DemoClockUiState.Visible(serverTime, isMoving = true))

        onText(R.string.settings_demo_locked).assertIsNotEnabled()
    }

    @Test
    fun explainsThatTheTimeWasNotMoved() {
        setScreen(SettingsUiState.Success(ReminderSettings()), DemoClockUiState.Visible(serverTime, hasMoveFailed = true))

        onText(R.string.settings_demo_move_failed).performScrollTo().assertIsDisplayed()
    }
}
