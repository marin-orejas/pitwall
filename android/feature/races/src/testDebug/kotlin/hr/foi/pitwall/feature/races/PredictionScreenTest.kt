package hr.foi.pitwall.feature.races

import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import hr.foi.pitwall.core.domain.Driver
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
