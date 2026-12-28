package hr.foi.pitwall.feature.leagues

import android.content.Context
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.isNotSelected
import androidx.compose.ui.test.isSelected
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import hr.foi.pitwall.core.domain.LeagueStandings
import hr.foi.pitwall.core.domain.Standing
import hr.foi.pitwall.core.ui.R as UiR
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w411dp-h891dp")
class StandingsScreenTest {
    @get:Rule
    val composeRule = createComposeRule()

    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val scored = LeagueStandings(
        leagueName = "Ured",
        hasScores = true,
        standings = listOf(
            Standing(userId = 7, displayName = "Ana", position = 1, points = 25, isCurrentUser = false),
            Standing(userId = 9, displayName = "Ivo", position = 1, points = 25, isCurrentUser = true),
            Standing(userId = 4, displayName = null, position = 3, points = 8, isCurrentUser = false),
        ),
    )

    private fun setScreen(
        state: StandingsUiState,
        onBack: () -> Unit = {},
        onRacesClick: () -> Unit = {},
        onRetry: () -> Unit = {},
    ) {
        composeRule.setContent {
            StandingsScreen(uiState = state, onBack = onBack, onRacesClick = onRacesClick, onRetry = onRetry)
        }
    }

    private fun text(id: Int, vararg args: Any) = context.getString(id, *args)

    @Test
    fun showsEveryMemberWithPositionAndPoints() {
        setScreen(StandingsUiState.Success(scored))

        val rows = composeRule.onAllNodes(isSelected().or(isNotSelected()))
        rows.assertCountEquals(3)
        rows[0].assertTextEquals("1", "Ana", text(R.string.leagues_standings_points, 25))
        rows[1].assertTextEquals("1", "Ivo", text(R.string.leagues_standings_points, 25))
        rows[2].assertTextEquals(
            "3",
            text(R.string.leagues_player_without_name, 4),
            text(R.string.leagues_standings_points, 8),
        )
    }

    @Test
    fun highlightsOnlyTheRowOfTheCurrentUser() {
        setScreen(StandingsUiState.Success(scored))

        composeRule.onNode(isSelected())
            .assertTextEquals("1", "Ivo", text(R.string.leagues_standings_points, 25))
    }

    @Test
    fun hidesTheMessageOnceScoringHasStarted() {
        setScreen(StandingsUiState.Success(scored))

        composeRule.onNodeWithText(text(R.string.leagues_standings_not_started)).assertDoesNotExist()
    }

    @Test
    fun showsThatScoringHasNotStarted() {
        setScreen(StandingsUiState.Success(scored.copy(hasScores = false)))

        composeRule.onNodeWithText(text(R.string.leagues_standings_not_started)).assertIsDisplayed()
    }

    @Test
    fun opensTheRaces() {
        var opened = false
        setScreen(StandingsUiState.Success(scored), onRacesClick = { opened = true })

        composeRule.onNodeWithText(text(R.string.leagues_races)).performClick()

        assertEquals(true, opened)
    }

    @Test
    fun goesBack() {
        var wentBack = false
        setScreen(StandingsUiState.Success(scored), onBack = { wentBack = true })

        composeRule.onNodeWithText(text(R.string.leagues_back)).performClick()

        assertEquals(true, wentBack)
    }

    @Test
    fun showsErrorWithRetry() {
        var retried = false
        setScreen(StandingsUiState.Error, onRetry = { retried = true })

        composeRule.onNodeWithText(text(UiR.string.ui_retry)).performClick()

        assertEquals(true, retried)
    }
}
