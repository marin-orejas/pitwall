package hr.foi.pitwall.feature.leagues

import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.isSelected
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import hr.foi.pitwall.core.domain.Driver
import hr.foi.pitwall.core.domain.LeagueRace
import hr.foi.pitwall.core.domain.LeagueRaceStatus
import hr.foi.pitwall.core.domain.MemberPicks
import hr.foi.pitwall.core.domain.MemberRace
import hr.foi.pitwall.core.ui.R as UiR
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w411dp-h891dp")
class LeagueRaceScreenTest {
    @get:Rule
    val composeRule = createComposeRule()

    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val picks = MemberPicks(
        pole = Driver(1, "Lando", "Norris"),
        first = Driver(2, "Max", "Verstappen"),
        second = Driver(3, "Charles", "Leclerc"),
        third = Driver(4, "George", "Russell"),
        fastestLap = Driver(5, "Oscar", "Piastri"),
    )
    private val ana = MemberRace(
        userId = 7,
        displayName = "Ana",
        isCurrentUser = false,
        hasPrediction = true,
        picks = null,
        points = null,
    )
    private val nameless = MemberRace(
        userId = 4,
        displayName = null,
        isCurrentUser = true,
        hasPrediction = false,
        picks = null,
        points = null,
    )
    private val open = LeagueRace("Las Vegas Grand Prix", LeagueRaceStatus.Open, listOf(ana, nameless))
    private val awaiting = open.copy(
        status = LeagueRaceStatus.AwaitingResults,
        members = listOf(ana.copy(picks = picks), nameless),
    )
    private val scored = open.copy(
        status = LeagueRaceStatus.Scored,
        members = listOf(ana.copy(picks = picks, points = 15), nameless.copy(points = 0)),
    )

    private fun setScreen(state: LeagueRaceUiState, onBack: () -> Unit = {}, onRetry: () -> Unit = {}) {
        composeRule.setContent { LeagueRaceScreen(uiState = state, onBack = onBack, onRetry = onRetry) }
    }

    private fun text(id: Int, vararg args: Any) = context.getString(id, *args)

    private fun assertAnaPicksAreShown() {
        composeRule.onNodeWithText("Ana")
            .assertTextContains(text(R.string.leagues_race_pole, "Lando Norris"))
            .assertTextContains(text(R.string.leagues_race_podium, "Max Verstappen", "Charles Leclerc", "George Russell"))
            .assertTextContains(text(R.string.leagues_race_fastest_lap, "Oscar Piastri"))
    }

    @Test
    fun showsOnlyWhoHasPredictedBeforeTheLock() {
        setScreen(LeagueRaceUiState.Success(open))

        composeRule.onNodeWithText("Las Vegas Grand Prix").assertIsDisplayed()
        composeRule.onNodeWithText(text(R.string.leagues_race_open)).assertIsDisplayed()
        composeRule.onNodeWithText("Ana").assertTextEquals("Ana", text(R.string.leagues_race_predicted))
        composeRule.onNode(isSelected())
            .assertTextEquals(text(R.string.leagues_player_without_name, 4), text(R.string.leagues_race_not_predicted))
    }

    @Test
    fun showsPredictionsAndThatTheLockedRaceAwaitsResults() {
        setScreen(LeagueRaceUiState.Success(awaiting))

        composeRule.onNodeWithText(text(R.string.leagues_race_awaiting_results)).assertIsDisplayed()
        composeRule.onNodeWithText(text(R.string.leagues_race_open)).assertDoesNotExist()
        assertAnaPicksAreShown()
    }

    @Test
    fun showsThePointsOfEveryMemberOfAScoredRace() {
        setScreen(LeagueRaceUiState.Success(scored))

        composeRule.onNodeWithText("Ana").assertTextContains(text(R.string.leagues_standings_points, 15))
        composeRule.onNode(isSelected()).assertTextContains(text(R.string.leagues_standings_points, 0))
        composeRule.onNodeWithText(text(R.string.leagues_race_awaiting_results)).assertDoesNotExist()
        assertAnaPicksAreShown()
    }

    @Test
    fun goesBack() {
        var wentBack = false
        setScreen(LeagueRaceUiState.Success(scored), onBack = { wentBack = true })

        composeRule.onNodeWithText(text(R.string.leagues_back)).performClick()

        assertEquals(true, wentBack)
    }

    @Test
    fun showsErrorWithRetry() {
        var retried = false
        setScreen(LeagueRaceUiState.Error, onRetry = { retried = true })

        composeRule.onNodeWithText(text(UiR.string.ui_retry)).performClick()

        assertEquals(true, retried)
    }
}
