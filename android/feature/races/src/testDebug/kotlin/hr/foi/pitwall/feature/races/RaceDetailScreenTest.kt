package hr.foi.pitwall.feature.races

import android.content.Context
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import hr.foi.pitwall.core.domain.RaceSession
import hr.foi.pitwall.core.domain.RaceWeekend
import hr.foi.pitwall.core.domain.SessionType
import hr.foi.pitwall.core.ui.R as UiR
import java.time.Instant
import java.time.ZoneId
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w411dp-h891dp")
class RaceDetailScreenTest {
    @get:Rule
    val composeRule = createComposeRule()

    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val zagreb = ZoneId.of("Europe/Zagreb")

    private val chinaSprintWeekend = RaceWeekend(
        id = 2,
        round = 2,
        name = "Chinese Grand Prix",
        circuitName = "Shanghai International Circuit",
        locality = "Shanghai",
        country = "China",
        predictionLocksAt = Instant.parse("2026-03-14T07:00:00Z"),
        sessions = listOf(
            RaceSession(SessionType.FirstPractice, Instant.parse("2026-03-13T03:30:00Z")),
            RaceSession(SessionType.SprintQualifying, Instant.parse("2026-03-13T07:30:00Z")),
            RaceSession(SessionType.Sprint, Instant.parse("2026-03-14T03:00:00Z")),
            RaceSession(SessionType.Qualifying, Instant.parse("2026-03-14T07:00:00Z")),
            RaceSession(SessionType.Race, Instant.parse("2026-03-15T07:00:00Z")),
        ),
    )

    private fun setScreen(
        state: RaceDetailUiState,
        onBack: () -> Unit = {},
        onRetry: () -> Unit = {},
        onPredictionClick: () -> Unit = {},
    ) {
        composeRule.setContent {
            RaceDetailScreen(
                uiState = state,
                zone = zagreb,
                onBack = onBack,
                onRetry = onRetry,
                onPredictionClick = onPredictionClick,
            )
        }
    }

    @Test
    fun opensThePrediction() {
        var opened = false
        setScreen(RaceDetailUiState.Success(chinaSprintWeekend), onPredictionClick = { opened = true })

        composeRule.onNodeWithText(context.getString(R.string.races_prediction_title)).performClick()

        assertTrue(opened)
    }

    @Test
    fun showsEverySprintWeekendSessionWithLabel() {
        setScreen(RaceDetailUiState.Success(chinaSprintWeekend))

        composeRule.onNodeWithText(chinaSprintWeekend.name).assertIsDisplayed()
        composeRule.onNodeWithText(context.getString(R.string.races_session_first_practice)).assertIsDisplayed()
        composeRule.onNodeWithText(context.getString(R.string.races_session_sprint_qualifying)).assertIsDisplayed()
        composeRule.onNodeWithText(context.getString(R.string.races_session_sprint)).assertIsDisplayed()
        composeRule.onNodeWithText(context.getString(R.string.races_session_qualifying)).assertIsDisplayed()
        composeRule.onNodeWithText(context.getString(R.string.races_session_race)).assertIsDisplayed()
    }

    @Test
    fun showsEverySessionInLocalTime() {
        setScreen(RaceDetailUiState.Success(chinaSprintWeekend))

        composeRule.onNodeWithText("petak 13.3. 04:30", substring = true).assertIsDisplayed()
        composeRule.onNodeWithText("petak 13.3. 08:30", substring = true).assertIsDisplayed()
        composeRule.onNodeWithText("subota 14.3. 04:00", substring = true).assertIsDisplayed()
        composeRule.onNodeWithText("subota 14.3. 08:00", substring = true).assertIsDisplayed()
        composeRule.onNodeWithText("nedjelja 15.3. 08:00", substring = true).assertIsDisplayed()
    }

    @Test
    fun marksMainQualifyingOnSprintWeekend() {
        setScreen(RaceDetailUiState.Success(chinaSprintWeekend))

        composeRule.onAllNodesWithText(context.getString(R.string.races_main_qualifying_note)).assertCountEquals(1)
    }

    @Test
    fun goesBack() {
        var wentBack = false
        setScreen(RaceDetailUiState.Success(chinaSprintWeekend), onBack = { wentBack = true })

        composeRule.onNodeWithText(context.getString(R.string.races_back)).performClick()

        assertTrue(wentBack)
    }

    @Test
    fun showsErrorWithRetry() {
        var retried = false
        setScreen(RaceDetailUiState.Error, onRetry = { retried = true })

        composeRule.onNodeWithText(context.getString(UiR.string.ui_load_failed)).assertIsDisplayed()
        composeRule.onNodeWithText(context.getString(UiR.string.ui_retry)).performClick()

        assertTrue(retried)
    }
}
