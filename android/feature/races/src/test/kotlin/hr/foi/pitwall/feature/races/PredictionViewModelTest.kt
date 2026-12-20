package hr.foi.pitwall.feature.races

import hr.foi.pitwall.core.domain.Driver
import hr.foi.pitwall.core.domain.Prediction
import hr.foi.pitwall.core.domain.PredictionRepository
import java.io.IOException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class PredictionViewModelTest {
    @Before
    fun setMainDispatcher() {
        Dispatchers.setMain(StandardTestDispatcher())
    }

    @After
    fun resetMainDispatcher() {
        Dispatchers.resetMain()
    }

    private class FakePredictionRepository(
        var drivers: Result<List<Driver>>,
        predictions: Map<Int, Prediction> = emptyMap(),
    ) : PredictionRepository {
        private val stored = predictions.toMutableMap()
        val sent = mutableListOf<Pair<Int, Prediction>>()
        var predictionFailure: IOException? = null
        var saveFailure: IOException? = null
        var saveGate: CompletableDeferred<Unit>? = null

        override suspend fun getDrivers(): Result<List<Driver>> = drivers

        override suspend fun getPrediction(raceId: Int): Result<Prediction?> =
            predictionFailure?.let { Result.failure(it) } ?: Result.success(stored[raceId])

        override suspend fun savePrediction(raceId: Int, prediction: Prediction): Result<Unit> {
            sent += raceId to prediction
            saveGate?.await()
            saveFailure?.let { return Result.failure(it) }
            stored[raceId] = prediction
            return Result.success(Unit)
        }
    }

    private val raceId = 42
    private val otherRaceId = 43

    private val norris = Driver(1, "Lando", "Norris")
    private val verstappen = Driver(2, "Max", "Verstappen")
    private val leclerc = Driver(3, "Charles", "Leclerc")
    private val russell = Driver(4, "George", "Russell")
    private val piastri = Driver(5, "Oscar", "Piastri")
    private val hamilton = Driver(6, "Lewis", "Hamilton")
    private val drivers = listOf(norris, verstappen, leclerc, russell, piastri, hamilton)

    private val prediction = Prediction(
        poleDriverId = norris.id,
        firstDriverId = verstappen.id,
        secondDriverId = leclerc.id,
        thirdDriverId = russell.id,
        fastestLapDriverId = piastri.id,
    )
    private val picks = mapOf(
        PredictionField.Pole to norris.id,
        PredictionField.First to verstappen.id,
        PredictionField.Second to leclerc.id,
        PredictionField.Third to russell.id,
        PredictionField.FastestLap to piastri.id,
    )

    private fun emptyRepository() = FakePredictionRepository(Result.success(drivers))

    private fun repositoryWithPrediction() =
        FakePredictionRepository(Result.success(drivers), mapOf(raceId to prediction))

    private fun TestScope.loadedViewModel(repository: PredictionRepository): PredictionViewModel {
        val viewModel = PredictionViewModel(raceId, repository)
        advanceUntilIdle()
        return viewModel
    }

    private fun PredictionViewModel.pickAll(picks: Map<PredictionField, Int>) =
        picks.forEach { (field, driverId) -> pick(field, driverId) }

    private fun PredictionViewModel.canSave(): Boolean? =
        (uiState.value as? PredictionUiState.Success)?.canSave

    @Test
    fun showsLoadingUntilDriversAndPredictionAreLoaded() = runTest {
        val viewModel = PredictionViewModel(raceId, emptyRepository())
        val initial = viewModel.uiState.value
        advanceUntilIdle()

        assertEquals(PredictionUiState.Loading, initial)
        assertEquals(
            PredictionUiState.Success(drivers, emptyMap(), SaveStatus.NotSaved),
            viewModel.uiState.value,
        )
    }

    @Test
    fun showsThePredictionSavedForItsRace() = runTest {
        val otherPrediction = Prediction(
            poleDriverId = hamilton.id,
            firstDriverId = hamilton.id,
            secondDriverId = norris.id,
            thirdDriverId = piastri.id,
            fastestLapDriverId = hamilton.id,
        )
        val repository = FakePredictionRepository(
            Result.success(drivers),
            mapOf(raceId to prediction, otherRaceId to otherPrediction),
        )

        val viewModel = loadedViewModel(repository)

        assertEquals(
            PredictionUiState.Success(drivers, picks, SaveStatus.NotSaved),
            viewModel.uiState.value,
        )
    }

    @Test
    fun leavesOutPredictedDriverWhoIsNoLongerInTheList() = runTest {
        val remaining = drivers - leclerc
        val repository = FakePredictionRepository(Result.success(remaining), mapOf(raceId to prediction))

        val viewModel = loadedViewModel(repository)

        assertEquals(
            PredictionUiState.Success(remaining, picks - PredictionField.Second),
            viewModel.uiState.value,
        )
    }

    @Test
    fun showsErrorWhenDriversCannotBeLoaded() = runTest {
        val repository = FakePredictionRepository(Result.failure(IOException()))

        val viewModel = loadedViewModel(repository)

        assertEquals(PredictionUiState.Error, viewModel.uiState.value)
    }

    @Test
    fun showsErrorWhenPredictionCannotBeLoaded() = runTest {
        val repository = emptyRepository()
        repository.predictionFailure = IOException()

        val viewModel = loadedViewModel(repository)

        assertEquals(PredictionUiState.Error, viewModel.uiState.value)
    }

    @Test
    fun showsEmptyWhenThereAreNoDrivers() = runTest {
        val repository = FakePredictionRepository(Result.success(emptyList()))

        val viewModel = loadedViewModel(repository)

        assertEquals(PredictionUiState.Empty, viewModel.uiState.value)
    }

    @Test
    fun showsPredictionWhenRetrySucceedsAfterError() = runTest {
        val repository = repositoryWithPrediction()
        repository.predictionFailure = IOException()
        val viewModel = loadedViewModel(repository)
        repository.predictionFailure = null

        viewModel.retry()
        val retrying = viewModel.uiState.value
        advanceUntilIdle()

        assertEquals(PredictionUiState.Loading, retrying)
        assertEquals(PredictionUiState.Success(drivers, picks), viewModel.uiState.value)
    }

    @Test
    fun setsThePickedFieldAndKeepsTheOthers() = runTest {
        val viewModel = loadedViewModel(emptyRepository())

        viewModel.pick(PredictionField.Pole, norris.id)
        viewModel.pick(PredictionField.First, verstappen.id)

        assertEquals(
            PredictionUiState.Success(
                drivers,
                mapOf(PredictionField.Pole to norris.id, PredictionField.First to verstappen.id),
            ),
            viewModel.uiState.value,
        )
    }

    @Test
    fun replacesTheDriverOfAnAlreadyPickedField() = runTest {
        val viewModel = loadedViewModel(repositoryWithPrediction())

        viewModel.pick(PredictionField.Third, hamilton.id)

        assertEquals(
            PredictionUiState.Success(drivers, picks + (PredictionField.Third to hamilton.id)),
            viewModel.uiState.value,
        )
    }

    @Test
    fun ignoresPickWhileLoading() = runTest {
        val viewModel = PredictionViewModel(raceId, emptyRepository())

        viewModel.pick(PredictionField.Pole, norris.id)
        val afterPick = viewModel.uiState.value
        advanceUntilIdle()

        assertEquals(PredictionUiState.Loading, afterPick)
        assertEquals(PredictionUiState.Success(drivers), viewModel.uiState.value)
    }

    @Test
    fun ignoresPickAfterFailedLoad() = runTest {
        val viewModel = loadedViewModel(FakePredictionRepository(Result.failure(IOException())))

        viewModel.pick(PredictionField.Pole, norris.id)

        assertEquals(PredictionUiState.Error, viewModel.uiState.value)
    }

    @Test
    fun ignoresPickWhileSaving() = runTest {
        val repository = repositoryWithPrediction()
        repository.saveGate = CompletableDeferred()
        val viewModel = loadedViewModel(repository)
        viewModel.save()
        advanceUntilIdle()

        viewModel.pick(PredictionField.Pole, hamilton.id)

        assertEquals(
            PredictionUiState.Success(drivers, picks, SaveStatus.Saving),
            viewModel.uiState.value,
        )
    }

    @Test
    fun allowsSavingOnlyWhenAllFieldsAreFilled() = runTest {
        val viewModel = loadedViewModel(emptyRepository())

        val canSaveAfterEachPick = picks.map { (field, driverId) ->
            viewModel.pick(field, driverId)
            viewModel.canSave()
        }

        assertEquals(listOf(false, false, false, false, true), canSaveAfterEachPick)
    }

    @Test
    fun doesNotAllowSavingWhileSaving() = runTest {
        val repository = repositoryWithPrediction()
        repository.saveGate = CompletableDeferred()
        val viewModel = loadedViewModel(repository)

        viewModel.save()
        advanceUntilIdle()

        assertEquals(false, viewModel.canSave())
    }

    @Test
    fun sendsNothingWhenAFieldIsMissing() = runTest {
        val repository = emptyRepository()
        val viewModel = loadedViewModel(repository)
        val incomplete = picks - PredictionField.FastestLap
        viewModel.pickAll(incomplete)

        viewModel.save()
        advanceUntilIdle()

        assertEquals(emptyList<Pair<Int, Prediction>>(), repository.sent)
        assertEquals(
            PredictionUiState.Success(drivers, incomplete, SaveStatus.NotSaved),
            viewModel.uiState.value,
        )
    }

    @Test
    fun rejectsSameDriverOnFirstAndSecondPlace() =
        assertPodiumDuplicateIsRejected(PredictionField.First, PredictionField.Second)

    @Test
    fun rejectsSameDriverOnFirstAndThirdPlace() =
        assertPodiumDuplicateIsRejected(PredictionField.First, PredictionField.Third)

    @Test
    fun rejectsSameDriverOnSecondAndThirdPlace() =
        assertPodiumDuplicateIsRejected(PredictionField.Second, PredictionField.Third)

    private fun assertPodiumDuplicateIsRejected(one: PredictionField, other: PredictionField) = runTest {
        val repository = emptyRepository()
        val viewModel = loadedViewModel(repository)
        val duplicate = picks + mapOf(one to hamilton.id, other to hamilton.id)
        viewModel.pickAll(duplicate)

        viewModel.save()
        advanceUntilIdle()

        assertEquals(emptyList<Pair<Int, Prediction>>(), repository.sent)
        assertEquals(
            PredictionUiState.Success(drivers, duplicate, SaveStatus.DuplicatePodiumDriver),
            viewModel.uiState.value,
        )
    }

    @Test
    fun clearsTheDuplicateErrorOnTheNextPick() = runTest {
        val viewModel = loadedViewModel(emptyRepository())
        viewModel.pickAll(picks + (PredictionField.Second to verstappen.id))
        viewModel.save()
        advanceUntilIdle()

        viewModel.pick(PredictionField.Second, leclerc.id)

        assertEquals(
            PredictionUiState.Success(drivers, picks, SaveStatus.NotSaved),
            viewModel.uiState.value,
        )
    }

    @Test
    fun savesWhenPoleAndFastestLapRepeatAPodiumDriver() = runTest {
        val repository = emptyRepository()
        val viewModel = loadedViewModel(repository)
        val repeated = picks + mapOf(
            PredictionField.Pole to verstappen.id,
            PredictionField.FastestLap to verstappen.id,
        )
        viewModel.pickAll(repeated)

        viewModel.save()
        advanceUntilIdle()

        assertEquals(
            listOf(
                raceId to prediction.copy(
                    poleDriverId = verstappen.id,
                    fastestLapDriverId = verstappen.id,
                ),
            ),
            repository.sent,
        )
        assertEquals(
            PredictionUiState.Success(drivers, repeated, SaveStatus.Saved),
            viewModel.uiState.value,
        )
    }

    @Test
    fun sendsEveryPickedDriverInItsFieldForItsRace() = runTest {
        val repository = emptyRepository()
        val viewModel = loadedViewModel(repository)
        viewModel.pickAll(picks)

        viewModel.save()
        advanceUntilIdle()

        assertEquals(listOf(raceId to prediction), repository.sent)
    }

    @Test
    fun showsSavingUntilThePredictionIsSaved() = runTest {
        val repository = emptyRepository()
        val gate = CompletableDeferred<Unit>()
        repository.saveGate = gate
        val viewModel = loadedViewModel(repository)
        viewModel.pickAll(picks)

        viewModel.save()
        advanceUntilIdle()
        val whileSaving = viewModel.uiState.value
        gate.complete(Unit)
        advanceUntilIdle()

        assertEquals(PredictionUiState.Success(drivers, picks, SaveStatus.Saving), whileSaving)
        assertEquals(
            PredictionUiState.Success(drivers, picks, SaveStatus.Saved),
            viewModel.uiState.value,
        )
    }

    @Test
    fun showsTheSavedPredictionWhenOpenedAgain() = runTest {
        val repository = emptyRepository()
        val viewModel = loadedViewModel(repository)
        viewModel.pickAll(picks)
        viewModel.save()
        advanceUntilIdle()

        val reopened = loadedViewModel(repository)

        assertEquals(
            PredictionUiState.Success(drivers, picks, SaveStatus.NotSaved),
            reopened.uiState.value,
        )
    }

    @Test
    fun replacesTheExistingPredictionWithChangedDrivers() = runTest {
        val repository = repositoryWithPrediction()
        val viewModel = loadedViewModel(repository)
        viewModel.pick(PredictionField.First, hamilton.id)

        viewModel.save()
        advanceUntilIdle()

        assertEquals(listOf(raceId to prediction.copy(firstDriverId = hamilton.id)), repository.sent)
    }

    @Test
    fun marksThePredictionNotSavedWhenChangedAfterSaving() = runTest {
        val viewModel = loadedViewModel(repositoryWithPrediction())
        viewModel.save()
        advanceUntilIdle()

        viewModel.pick(PredictionField.Pole, hamilton.id)

        assertEquals(
            PredictionUiState.Success(
                drivers,
                picks + (PredictionField.Pole to hamilton.id),
                SaveStatus.NotSaved,
            ),
            viewModel.uiState.value,
        )
    }

    @Test
    fun keepsThePicksWhenSavingFails() = runTest {
        val repository = emptyRepository()
        repository.saveFailure = IOException()
        val viewModel = loadedViewModel(repository)
        viewModel.pickAll(picks)

        viewModel.save()
        advanceUntilIdle()

        assertEquals(
            PredictionUiState.Success(drivers, picks, SaveStatus.Failed),
            viewModel.uiState.value,
        )
    }

    @Test
    fun savesOnTheNextAttemptAfterAFailure() = runTest {
        val repository = repositoryWithPrediction()
        repository.saveFailure = IOException()
        val viewModel = loadedViewModel(repository)
        viewModel.save()
        advanceUntilIdle()
        repository.saveFailure = null

        viewModel.save()
        advanceUntilIdle()

        assertEquals(
            PredictionUiState.Success(drivers, picks, SaveStatus.Saved),
            viewModel.uiState.value,
        )
    }

    @Test
    fun sendsOnceWhenSaveIsCalledTwiceInARow() = runTest {
        val repository = repositoryWithPrediction()
        val viewModel = loadedViewModel(repository)

        viewModel.save()
        viewModel.save()
        advanceUntilIdle()

        assertEquals(1, repository.sent.size)
    }

    @Test
    fun sendsNothingMoreWhileASaveIsInProgress() = runTest {
        val repository = repositoryWithPrediction()
        repository.saveGate = CompletableDeferred()
        val viewModel = loadedViewModel(repository)
        viewModel.save()
        advanceUntilIdle()

        viewModel.save()
        advanceUntilIdle()

        assertEquals(1, repository.sent.size)
    }
}
