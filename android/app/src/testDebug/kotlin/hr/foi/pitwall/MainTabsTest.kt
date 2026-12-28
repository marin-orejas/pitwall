package hr.foi.pitwall

import android.content.Context
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class MainTabsTest {
    @get:Rule
    val composeRule = createComposeRule()

    private val context = ApplicationProvider.getApplicationContext<Context>()
    private var reminderRaceId by mutableStateOf<Int?>(null)

    @Before
    fun setTabs() {
        composeRule.setContent {
            MainTabs(reminderRaceId = reminderRaceId) { tab ->
                var isRaceOpen by rememberSaveable { mutableStateOf(false) }
                Button(onClick = { isRaceOpen = true }) {
                    Text(text = if (isRaceOpen) "$tab: open" else "$tab: closed")
                }
            }
        }
    }

    private fun openTab(label: Int) = composeRule.onNodeWithText(context.getString(label)).performClick()

    @Test
    fun startsWithTheRaces() {
        composeRule.onNodeWithText("Races: closed").assertIsDisplayed()
    }

    @Test
    fun keepsTheOpenRaceWhenSwitchingTabs() {
        composeRule.onNodeWithText("Races: closed").performClick()

        openTab(R.string.tab_leagues)
        composeRule.onNodeWithText("Leagues: closed").assertIsDisplayed()
        openTab(R.string.tab_races)

        composeRule.onNodeWithText("Races: open").assertIsDisplayed()
    }

    @Test
    fun returnsToTheRacesWhenAReminderIsTapped() {
        openTab(R.string.tab_leagues)
        composeRule.onNodeWithText("Leagues: closed").assertIsDisplayed()

        reminderRaceId = 42

        composeRule.onNodeWithText("Races: closed").assertIsDisplayed()
    }
}
