package hr.foi.pitwall.feature.races

import android.content.Context
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import hr.foi.pitwall.core.domain.RaceStatus
import hr.foi.pitwall.core.domain.RaceSummary
import hr.foi.pitwall.core.ui.R as UiR
import java.time.Instant
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w411dp-h891dp")
class CalendarScreenTest {
    @get:Rule
    val composeRule = createComposeRule()

    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val zagreb = ZoneId.of("Europe/Zagreb")

    private val brazil = RaceSummary(
        41, 21, "Brazilian Grand Prix", "São Paulo", "Brazil",
        Instant.parse("2026-11-08T17:00:00Z"), RaceStatus.Completed,
    )
    private val lasVegas = RaceSummary(
        42, 22, "Las Vegas Grand Prix", "Las Vegas", "USA",
        Instant.parse("2026-11-22T04:00:00Z"), RaceStatus.Upcoming,
    )
    private val qatar = RaceSummary(
        43, 23, "Qatar Grand Prix", "Lusail", "Qatar",
        Instant.parse("2026-11-29T16:00:00Z"), RaceStatus.Upcoming,
    )

    private fun setScreen(state: CalendarUiState, onRaceClick: (Int) -> Unit = {}, onRetry: () -> Unit = {}) {
        composeRule.setContent {
            CalendarScreen(uiState = state, zone = zagreb, onRaceClick = onRaceClick, onRetry = onRetry)
        }
    }

    @Test
    fun showsEveryRaceWithItsStatus() {
        setScreen(CalendarUiState.Success(listOf(brazil, lasVegas, qatar), lasVegas.id))

        composeRule.onNodeWithText(brazil.name).assertIsDisplayed()
        composeRule.onNodeWithText(lasVegas.name).assertIsDisplayed()
        composeRule.onNodeWithText(qatar.name).assertIsDisplayed()
        composeRule.onAllNodesWithText(context.getString(R.string.races_status_completed)).assertCountEquals(1)
        composeRule.onAllNodesWithText(context.getString(R.string.races_status_upcoming)).assertCountEquals(2)
    }

    @Test
    fun highlightsOnlyTheNextWeekend() {
        setScreen(CalendarUiState.Success(listOf(brazil, lasVegas, qatar), lasVegas.id))

        composeRule.onAllNodesWithText(context.getString(R.string.races_next_weekend)).assertCountEquals(1)
    }

    @Test
    fun highlightsNoWeekendWhenSeasonIsCompleted() {
        setScreen(CalendarUiState.Success(listOf(brazil), null))

        composeRule.onNodeWithText(brazil.name).assertIsDisplayed()
        composeRule.onNodeWithText(context.getString(R.string.races_next_weekend)).assertDoesNotExist()
    }

    @Test
    fun showsLasVegasRaceOnSundayInZagreb() {
        setScreen(CalendarUiState.Success(listOf(lasVegas), lasVegas.id))

        composeRule.onNodeWithText("nedjelja 22.11. 05:00", substring = true).assertIsDisplayed()
    }

    @Test
    fun showsUnknownTimeWhenRaceTimeIsMissing() {
        setScreen(CalendarUiState.Success(listOf(qatar.copy(raceStartsAt = null)), qatar.id))

        composeRule.onNodeWithText(context.getString(R.string.races_time_unknown)).assertIsDisplayed()
    }

    @Test
    fun opensTheClickedRace() {
        val clicked = mutableListOf<Int>()
        setScreen(CalendarUiState.Success(listOf(brazil, lasVegas, qatar), lasVegas.id), onRaceClick = { clicked += it })

        composeRule.onNodeWithText(qatar.name).performClick()

        assertEquals(listOf(qatar.id), clicked)
    }

    @Test
    fun showsErrorWithRetry() {
        var retried = false
        setScreen(CalendarUiState.Error, onRetry = { retried = true })

        composeRule.onNodeWithText(context.getString(UiR.string.ui_load_failed)).assertIsDisplayed()
        composeRule.onNodeWithText(context.getString(UiR.string.ui_retry)).performClick()

        assertTrue(retried)
    }

    @Test
    fun showsEmptyCalendarMessage() {
        setScreen(CalendarUiState.Empty)

        composeRule.onNodeWithText(context.getString(R.string.races_calendar_empty)).assertIsDisplayed()
    }
}
