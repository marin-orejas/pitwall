package hr.foi.pitwall.feature.races

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import hr.foi.pitwall.core.domain.Driver
import hr.foi.pitwall.core.domain.PredictionResult
import hr.foi.pitwall.core.domain.RuleScore
import hr.foi.pitwall.core.domain.ScoringRule
import hr.foi.pitwall.core.ui.R as UiR
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w411dp-h891dp")
class PredictionScreenTest {
    @get:Rule
    val composeRule = createComposeRule()

    private val context = ApplicationProvider.getApplicationContext<Context>()

    private val drivers = listOf(
        Driver(1, "Lando", "Norris"),
        Driver(2, "Max", "Verstappen"),
        Driver(3, "Charles", "Leclerc"),
        Driver(4, "George", "Russell"),
        Driver(5, "Oscar", "Piastri"),
    )
    private val allPicks = PredictionField.entries.zip(drivers.map { it.id }).toMap()

    private fun setScreen(
        state: PredictionUiState,
        onBack: () -> Unit = {},
        onRetry: () -> Unit = {},
        onPick: (PredictionField, Int) -> Unit = { _, _ -> },
        onSave: () -> Unit = {},
    ) {
        composeRule.setContent {
            PredictionScreen(uiState = state, onBack = onBack, onRetry = onRetry, onPick = onPick, onSave = onSave)
        }
    }

    private fun text(id: Int) = composeRule.onNodeWithText(context.getString(id))

    private val scoredState = PredictionUiState.Success(
        drivers,
        allPicks,
        isLocked = true,
        hasResults = true,
        result = PredictionResult(
            pole = drivers[1],
            podium = listOf(drivers[1], drivers[3], drivers[2]),
            fastestLap = null,
            points = 9,
            scores = listOf(
                RuleScore(ScoringRule.Pole, 0),
                RuleScore(ScoringRule.PodiumPosition, 5),
                RuleScore(ScoringRule.PodiumDriver, 4),
                RuleScore(ScoringRule.FullPodium, 0),
                RuleScore(ScoringRule.FastestLap, 0),
            ),
        ),
    )

    private fun SemanticsNodeInteraction.assertComparison(predicted: String, actual: String) {
        assertTextContains(context.getString(R.string.races_result_predicted, predicted))
        assertTextContains(context.getString(R.string.races_result_actual, actual))
    }

    @Test
    fun showsThePickedDriverInEveryField() {
        setScreen(PredictionUiState.Success(drivers, allPicks))

        text(R.string.races_prediction_pole).assertTextContains("Lando Norris")
        text(R.string.races_prediction_first).assertTextContains("Max Verstappen")
        text(R.string.races_prediction_second).assertTextContains("Charles Leclerc")
        text(R.string.races_prediction_third).assertTextContains("George Russell")
        text(R.string.races_prediction_fastest_lap).assertTextContains("Oscar Piastri")
    }

    @Test
    fun picksADriverFromTheList() {
        val picked = mutableListOf<Pair<PredictionField, Int>>()
        setScreen(PredictionUiState.Success(drivers), onPick = { field, driverId -> picked += field to driverId })

        text(R.string.races_prediction_second).performClick()
        composeRule.onNodeWithText("Charles Leclerc").performClick()

        assertEquals(listOf(PredictionField.Second to 3), picked)
    }

    @Test
    fun disablesSavingUntilEveryFieldIsFilled() {
        setScreen(PredictionUiState.Success(drivers, allPicks - PredictionField.FastestLap))

        text(R.string.races_prediction_save).assertIsNotEnabled()
    }

    @Test
    fun savesAFilledPrediction() {
        var saved = false
        setScreen(PredictionUiState.Success(drivers, allPicks), onSave = { saved = true })

        text(R.string.races_prediction_save).assertIsEnabled().performClick()

        assertTrue(saved)
    }

    @Test
    fun showsThatThePredictionIsSaved() {
        setScreen(PredictionUiState.Success(drivers, allPicks, SaveStatus.Saved))

        text(R.string.races_prediction_saved).assertIsDisplayed()
    }

    @Test
    fun showsErrorForTheSameDriverOnTwoPodiumPlaces() {
        setScreen(PredictionUiState.Success(drivers, allPicks, SaveStatus.DuplicatePodiumDriver))

        text(R.string.races_prediction_duplicate_driver).assertIsDisplayed()
    }

    @Test
    fun showsErrorWhenSavingFails() {
        setScreen(PredictionUiState.Success(drivers, allPicks, SaveStatus.Failed))

        text(R.string.races_prediction_save_failed).assertIsDisplayed()
    }

    @Test
    fun showsTheCountdownToTheLock() {
        setScreen(PredictionUiState.Success(drivers, timeUntilLock = 3.hours + 5.minutes + 9.seconds))

        composeRule.onNodeWithText("Zaključava se za 03:05:09").assertIsDisplayed()
    }

    @Test
    fun showsDaysInALongCountdown() {
        setScreen(PredictionUiState.Success(drivers, timeUntilLock = 2.days + 3.hours + 5.minutes + 9.seconds))

        composeRule.onNodeWithText("Zaključava se za 2 d 03:05:09").assertIsDisplayed()
    }

    @Test
    fun showsALockedPredictionAsReadOnly() {
        setScreen(PredictionUiState.Success(drivers, allPicks, isLocked = true))

        text(R.string.races_prediction_locked).assertIsDisplayed()
        text(R.string.races_prediction_pole).assertTextContains("Lando Norris").assertIsNotEnabled()
        text(R.string.races_prediction_save).assertDoesNotExist()
    }

    @Test
    fun showsThatNothingWasSavedBeforeTheLock() {
        setScreen(PredictionUiState.Success(drivers, isLocked = true))

        text(R.string.races_prediction_locked_empty).assertIsDisplayed()
    }

    @Test
    fun showsThatALockedRaceAwaitsResults() {
        setScreen(PredictionUiState.Success(drivers, allPicks, isLocked = true))

        text(R.string.races_awaiting_results).assertIsDisplayed()
    }

    @Test
    fun doesNotAwaitResultsBeforeTheLockOrOnceTheyArePublished() {
        var state by mutableStateOf(PredictionUiState.Success(drivers, allPicks))
        composeRule.setContent {
            PredictionScreen(uiState = state, onBack = {}, onRetry = {}, onPick = { _, _ -> }, onSave = {})
        }
        text(R.string.races_awaiting_results).assertDoesNotExist()

        state = PredictionUiState.Success(drivers, isLocked = true, hasResults = true)

        text(R.string.races_prediction_locked_empty).assertIsDisplayed()
        text(R.string.races_awaiting_results).assertDoesNotExist()
    }

    @Test
    fun showsThePredictionNextToTheResult() {
        setScreen(scoredState)

        text(R.string.races_prediction_pole).assertComparison("Lando Norris", "Max Verstappen")
        text(R.string.races_prediction_first).assertComparison("Max Verstappen", "Max Verstappen")
        text(R.string.races_prediction_second).assertComparison("Charles Leclerc", "George Russell")
        text(R.string.races_prediction_third).assertComparison("George Russell", "Charles Leclerc")
        text(R.string.races_prediction_fastest_lap)
            .assertComparison("Oscar Piastri", context.getString(R.string.races_result_unknown))
        text(R.string.races_prediction_save).assertDoesNotExist()
    }

    @Test
    fun showsThePointsForEveryRule() {
        setScreen(scoredState)

        composeRule.onNodeWithText(context.getString(R.string.races_result_points, 9)).assertExists()
        text(R.string.races_rule_pole).assertTextContains("0")
        text(R.string.races_rule_podium_position).assertTextContains("5")
        text(R.string.races_rule_podium_driver).assertTextContains("4")
        text(R.string.races_rule_full_podium).assertTextContains("0")
        text(R.string.races_rule_fastest_lap).assertTextContains("0")
    }

    @Test
    fun showsMessageWhenThereAreNoDrivers() {
        setScreen(PredictionUiState.Empty)

        text(R.string.races_prediction_no_drivers).assertIsDisplayed()
    }

    @Test
    fun showsErrorWithRetry() {
        var retried = false
        setScreen(PredictionUiState.Error, onRetry = { retried = true })

        text(UiR.string.ui_load_failed).assertIsDisplayed()
        text(UiR.string.ui_retry).performClick()

        assertTrue(retried)
    }

    @Test
    fun goesBack() {
        var wentBack = false
        setScreen(PredictionUiState.Success(drivers), onBack = { wentBack = true })

        text(R.string.races_back).performClick()

        assertTrue(wentBack)
    }
}
