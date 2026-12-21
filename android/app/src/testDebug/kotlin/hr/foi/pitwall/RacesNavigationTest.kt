package hr.foi.pitwall

import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class RacesNavigationTest {
    @get:Rule
    val composeRule = createComposeRule()

    private var reminderRaceId by mutableStateOf<Int?>(null)

    @Before
    fun setNavigation() {
        composeRule.setContent {
            RacesNavigation(
                reminderRaceId = reminderRaceId,
                onReminderOpened = { reminderRaceId = null },
                calendar = { onRaceClick -> Button(onClick = { onRaceClick(41) }) { Text(text = "Calendar") } },
                raceDetail = { raceId, _, onPredictionClick ->
                    Button(onClick = onPredictionClick) { Text(text = "Race $raceId") }
                },
                prediction = { raceId, onBack ->
                    val loadedRaceId = remember { raceId }
                    Button(onClick = onBack) { Text(text = "Prediction $loadedRaceId") }
                },
            )
        }
    }

    @Test
    fun opensThePredictionOfTheTappedReminder() {
        composeRule.onNodeWithText("Calendar").assertIsDisplayed()

        reminderRaceId = 42

        composeRule.onNodeWithText("Prediction 42").assertIsDisplayed()
        assertNull(reminderRaceId)
    }

    @Test
    fun opensThePredictionOfTheTappedReminderOverAnotherPrediction() {
        composeRule.onNodeWithText("Calendar").performClick()
        composeRule.onNodeWithText("Race 41").performClick()
        composeRule.onNodeWithText("Prediction 41").assertIsDisplayed()

        reminderRaceId = 42

        composeRule.onNodeWithText("Prediction 42").assertIsDisplayed()
    }

    @Test
    fun returnsToTheRaceOfTheTappedReminder() {
        reminderRaceId = 42

        composeRule.onNodeWithText("Prediction 42").performClick()

        composeRule.onNodeWithText("Race 42").assertIsDisplayed()
    }
}
