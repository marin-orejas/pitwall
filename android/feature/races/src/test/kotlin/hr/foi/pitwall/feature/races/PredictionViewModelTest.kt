package hr.foi.pitwall.feature.races

import hr.foi.pitwall.core.domain.Driver
import hr.foi.pitwall.core.domain.Prediction
import hr.foi.pitwall.core.domain.PredictionLockedException
import hr.foi.pitwall.core.domain.PredictionRepository
import hr.foi.pitwall.core.domain.PredictionResult
import hr.foi.pitwall.core.domain.RaceRepository
import hr.foi.pitwall.core.domain.RaceSummary
import hr.foi.pitwall.core.domain.RaceWeekend
import hr.foi.pitwall.core.domain.ReminderScheduler
import hr.foi.pitwall.core.domain.RuleScore
import hr.foi.pitwall.core.domain.ScoringRule
import hr.foi.pitwall.core.domain.ServerClock
import java.io.IOException
import java.time.Instant
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestCoroutineScheduler
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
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
        var saveFailure: Exception? = null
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

    private class FakeRaceRepository(var weekend: RaceWeekend?) : RaceRepository {
        override suspend fun getRaces(): Result<List<RaceSummary>> = Result.failure(IOException())

        override suspend fun getRace(id: Int): Result<RaceWeekend> =
            weekend?.takeIf { it.id == id }?.let { Result.success(it) } ?: Result.failure(IOException())
    }

    private class FakeServerClock(
        private val scheduler: TestCoroutineScheduler,
        var serverStart: Instant,
    ) : ServerClock {
        private var syncedStart: Instant? = null
        var syncFailure: IOException? = null
        var deviceAsleepFor = Duration.ZERO

        override suspend fun sync(): Result<Unit> {
            syncFailure?.let { return Result.failure(it) }
            syncedStart = serverStart
            return Result.success(Unit)
        }

        override fun now(): Instant = checkNotNull(syncedStart) { "The server clock is not synced" }
            .plusMillis(scheduler.currentTime + deviceAsleepFor.inWholeMilliseconds)
    }

    private class FakeReminderScheduler : ReminderScheduler {
        var isRescheduled = false

        override fun reschedule() {
            isRescheduled = true
        }

        override fun cancel() = Unit

        override suspend fun reset() = Unit
    }

    private val scheduler = FakeReminderScheduler()
    private val raceId = 42
    private val otherRaceId = 43
    private val lasVegasLocksAt = Instant.parse("2026-11-21T04:00:00Z")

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

    private val changedPicks = picks + (PredictionField.Pole to hamilton.id)

    private val result = PredictionResult(
        pole = norris,
        podium = listOf(verstappen, russell, leclerc),
        fastestLap = hamilton,
        points = 12,
        scores = listOf(
            RuleScore(ScoringRule.Pole, 3),
            RuleScore(ScoringRule.PodiumPosition, 5),
            RuleScore(ScoringRule.PodiumDriver, 4),
            RuleScore(ScoringRule.FullPodium, 0),
            RuleScore(ScoringRule.FastestLap, 0),
        ),
    )

    private fun scoredRepository() =
        FakePredictionRepository(Result.success(drivers), mapOf(raceId to prediction.copy(result = result)))

    private fun raceWithResults(predictionLocksAt: Instant?) =
        FakeRaceRepository(weekend(predictionLocksAt, hasResults = true))

    private fun weekend(predictionLocksAt: Instant?, hasResults: Boolean = false) = RaceWeekend(
        id = raceId,
        round = 22,
        name = "Las Vegas Grand Prix",
        circuitName = "Las Vegas Strip Street Circuit",
        locality = "Las Vegas",
        country = "United States",
        predictionLocksAt = predictionLocksAt,
        sessions = emptyList(),
        hasResults = hasResults,
    )

    private fun TestScope.serverClock(untilLock: Duration = 10.seconds) =
        FakeServerClock(testScheduler, lasVegasLocksAt.minusMillis(untilLock.inWholeMilliseconds))

    private fun TestScope.viewModelWithoutLock(repository: PredictionRepository) =
        PredictionViewModel(raceId, repository, FakeRaceRepository(weekend(null)), serverClock(), scheduler)

    private fun TestScope.loadedViewModel(repository: PredictionRepository): PredictionViewModel {
        val viewModel = viewModelWithoutLock(repository)
        advanceUntilIdle()
        return viewModel
    }

    private fun TestScope.lasVegasViewModel(
        repository: PredictionRepository,
        races: RaceRepository = FakeRaceRepository(weekend(lasVegasLocksAt)),
        clock: ServerClock = serverClock(),
    ): PredictionViewModel {
        val viewModel = PredictionViewModel(raceId, repository, races, clock, scheduler)
        runCurrent()
        return viewModel
    }

    private fun TestScope.passTime(duration: Duration) {
        advanceTimeBy(duration)
        runCurrent()
    }

    private fun lockedWith(picks: Map<PredictionField, Int>) = PredictionUiState.Success(
        drivers,
        picks,
        SaveStatus.NotSaved,
        timeUntilLock = null,
        isLocked = true,
    )

    private fun lockedWithResults(picks: Map<PredictionField, Int>, result: PredictionResult?) =
        lockedWith(picks).copy(hasResults = true, result = result)

    private fun PredictionViewModel.awaitsResults(): Boolean? =
        (uiState.value as? PredictionUiState.Success)?.awaitsResults

    private fun PredictionViewModel.pickAll(picks: Map<PredictionField, Int>) =
        picks.forEach { (field, driverId) -> pick(field, driverId) }

    private fun PredictionViewModel.canSave(): Boolean? =
        (uiState.value as? PredictionUiState.Success)?.canSave

    @Test
    fun reschedulesTheReminderWhenThePredictionIsSaved() = runTest {
        val viewModel = loadedViewModel(emptyRepository())
        viewModel.pickAll(picks)

        viewModel.save()
        advanceUntilIdle()

        assertTrue(scheduler.isRescheduled)
    }

    @Test
    fun keepsTheReminderWhenSavingFails() = runTest {
        val repository = emptyRepository()
        repository.saveFailure = IOException()
        val viewModel = loadedViewModel(repository)
        viewModel.pickAll(picks)

        viewModel.save()
        advanceUntilIdle()

        assertFalse(scheduler.isRescheduled)
    }

    @Test
    fun showsLoadingUntilDriversAndPredictionAreLoaded() = runTest {
        val viewModel = viewModelWithoutLock(emptyRepository())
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
        val viewModel = viewModelWithoutLock(emptyRepository())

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

    @Test
    fun showsTheTimeUntilTheLock() = runTest {
        val viewModel = lasVegasViewModel(repositoryWithPrediction())

        assertEquals(
            PredictionUiState.Success(drivers, picks, timeUntilLock = 10.seconds),
            viewModel.uiState.value,
        )
    }

    @Test
    fun countsDownEverySecond() = runTest {
        val viewModel = lasVegasViewModel(repositoryWithPrediction())

        passTime(1.seconds)

        assertEquals(
            PredictionUiState.Success(drivers, picks, timeUntilLock = 9.seconds),
            viewModel.uiState.value,
        )
    }

    @Test
    fun countsDownByTheServerClockAndNotByElapsedTicks() = runTest {
        val clock = serverClock()
        val viewModel = lasVegasViewModel(repositoryWithPrediction(), clock = clock)

        clock.deviceAsleepFor = 5.seconds
        passTime(1.seconds)

        assertEquals(
            PredictionUiState.Success(drivers, picks, timeUntilLock = 4.seconds),
            viewModel.uiState.value,
        )
    }

    @Test
    fun showsErrorWhenTheRaceCannotBeLoaded() = runTest {
        val viewModel = lasVegasViewModel(repositoryWithPrediction(), races = FakeRaceRepository(null))

        assertEquals(PredictionUiState.Error, viewModel.uiState.value)
    }

    @Test
    fun showsErrorWhenTheServerClockCannotBeSynced() = runTest {
        val clock = serverClock()
        clock.syncFailure = IOException()

        val viewModel = lasVegasViewModel(repositoryWithPrediction(), clock = clock)

        assertEquals(PredictionUiState.Error, viewModel.uiState.value)
    }

    @Test
    fun syncsTheServerClockAgainOnRetry() = runTest {
        val races = FakeRaceRepository(null)
        val clock = serverClock(untilLock = 10.seconds)
        val viewModel = lasVegasViewModel(repositoryWithPrediction(), races, clock)
        races.weekend = weekend(lasVegasLocksAt)
        clock.serverStart = lasVegasLocksAt.minusSeconds(5)

        viewModel.retry()
        runCurrent()

        assertEquals(
            PredictionUiState.Success(drivers, picks, timeUntilLock = 5.seconds),
            viewModel.uiState.value,
        )
    }

    @Test
    fun isLockedWhenOpenedExactlyAtTheLockTime() = runTest {
        val viewModel = lasVegasViewModel(
            repositoryWithPrediction(),
            clock = serverClock(untilLock = Duration.ZERO),
        )

        assertEquals(lockedWith(picks), viewModel.uiState.value)
    }

    @Test
    fun locksOnTimeWhenLessThanASecondIsLeft() = runTest {
        val viewModel = lasVegasViewModel(
            repositoryWithPrediction(),
            clock = serverClock(untilLock = 300.milliseconds),
        )

        passTime(300.milliseconds)

        assertEquals(lockedWith(picks), viewModel.uiState.value)
    }

    @Test
    fun dropsUnsavedPicksWhenTheCountdownReachesTheLock() = runTest {
        val viewModel = lasVegasViewModel(repositoryWithPrediction())
        viewModel.pick(PredictionField.Pole, hamilton.id)

        passTime(10.seconds)

        assertEquals(lockedWith(picks), viewModel.uiState.value)
    }

    @Test
    fun locksWithoutPicksWhenNothingWasSaved() = runTest {
        val viewModel = lasVegasViewModel(emptyRepository())
        viewModel.pickAll(picks)

        passTime(10.seconds)

        assertEquals(lockedWith(emptyMap()), viewModel.uiState.value)
    }

    @Test
    fun locksWithThePredictionSavedAfterLoading() = runTest {
        val viewModel = lasVegasViewModel(repositoryWithPrediction())
        viewModel.pickAll(changedPicks)
        viewModel.save()
        runCurrent()

        passTime(10.seconds)

        assertEquals(lockedWith(changedPicks), viewModel.uiState.value)
    }

    @Test
    fun doesNotAllowSavingWhenLocked() = runTest {
        val viewModel = lasVegasViewModel(repositoryWithPrediction())

        passTime(10.seconds)

        assertEquals(false, viewModel.canSave())
    }

    @Test
    fun ignoresPickWhenLocked() = runTest {
        val viewModel = lasVegasViewModel(repositoryWithPrediction())
        passTime(10.seconds)

        viewModel.pick(PredictionField.Pole, hamilton.id)

        assertEquals(lockedWith(picks), viewModel.uiState.value)
    }

    @Test
    fun sendsNothingWhenLocked() = runTest {
        val repository = repositoryWithPrediction()
        val viewModel = lasVegasViewModel(repository)
        passTime(10.seconds)

        viewModel.save()
        runCurrent()

        assertEquals(emptyList<Pair<Int, Prediction>>(), repository.sent)
    }

    @Test
    fun locksWhenTheBackendRejectsTheSaveBeforeTheCountdownEnds() = runTest {
        val repository = repositoryWithPrediction()
        repository.saveFailure = PredictionLockedException()
        val viewModel = lasVegasViewModel(repository)
        viewModel.pickAll(changedPicks)

        viewModel.save()
        runCurrent()

        assertEquals(lockedWith(picks), viewModel.uiState.value)
    }

    @Test
    fun staysLockedOnLaterTicksAfterTheBackendRejectsTheSave() = runTest {
        val repository = repositoryWithPrediction()
        repository.saveFailure = PredictionLockedException()
        val viewModel = lasVegasViewModel(repository)
        viewModel.save()
        runCurrent()

        passTime(2.seconds)

        assertEquals(lockedWith(picks), viewModel.uiState.value)
    }

    @Test
    fun keepsPicksAndSaveStatusWhenTheCountdownTicks() = runTest {
        val repository = repositoryWithPrediction()
        repository.saveFailure = IOException()
        val viewModel = lasVegasViewModel(repository)
        viewModel.pickAll(changedPicks)
        viewModel.save()
        runCurrent()

        passTime(1.seconds)

        assertEquals(
            PredictionUiState.Success(drivers, changedPicks, SaveStatus.Failed, timeUntilLock = 9.seconds),
            viewModel.uiState.value,
        )
    }

    @Test
    fun keepsCountingDownDuringAndAfterASave() = runTest {
        val repository = repositoryWithPrediction()
        val gate = CompletableDeferred<Unit>()
        repository.saveGate = gate
        val viewModel = lasVegasViewModel(repository)
        viewModel.save()

        passTime(2.seconds)
        val whileSaving = viewModel.uiState.value
        gate.complete(Unit)
        runCurrent()

        assertEquals(
            PredictionUiState.Success(drivers, picks, SaveStatus.Saving, timeUntilLock = 8.seconds),
            whileSaving,
        )
        assertEquals(
            PredictionUiState.Success(drivers, picks, SaveStatus.Saved, timeUntilLock = 8.seconds),
            viewModel.uiState.value,
        )
    }

    @Test
    fun showsTheSentPicksWhenASaveIsAcceptedAfterTheCountdownEnds() = runTest {
        val repository = repositoryWithPrediction()
        val gate = CompletableDeferred<Unit>()
        repository.saveGate = gate
        val viewModel = lasVegasViewModel(repository)
        viewModel.pickAll(changedPicks)
        viewModel.save()

        passTime(10.seconds)
        val atTheLock = viewModel.uiState.value
        gate.complete(Unit)
        runCurrent()

        assertEquals(lockedWith(picks), atTheLock)
        assertEquals(lockedWith(changedPicks), viewModel.uiState.value)
    }

    @Test
    fun keepsThePreviousPredictionWhenASaveFailsAfterTheCountdownEnds() = runTest {
        val repository = repositoryWithPrediction()
        val gate = CompletableDeferred<Unit>()
        repository.saveGate = gate
        repository.saveFailure = IOException()
        val viewModel = lasVegasViewModel(repository)
        viewModel.pickAll(changedPicks)
        viewModel.save()

        passTime(10.seconds)
        gate.complete(Unit)
        runCurrent()

        assertEquals(lockedWith(picks), viewModel.uiState.value)
    }

    @Test
    fun showsTheResultWithThePredictionOfARaceWithResults() = runTest {
        val viewModel = lasVegasViewModel(
            scoredRepository(),
            races = raceWithResults(lasVegasLocksAt),
            clock = serverClock(untilLock = (-10).seconds),
        )

        assertEquals(lockedWithResults(picks, result), viewModel.uiState.value)
        assertEquals(false, viewModel.awaitsResults())
    }

    @Test
    fun raceWithResultsStaysLockedWithoutCountdownBeforeItsLockTime() = runTest {
        val viewModel = lasVegasViewModel(scoredRepository(), races = raceWithResults(lasVegasLocksAt))
        val opened = viewModel.uiState.value

        passTime(11.seconds)

        assertEquals(lockedWithResults(picks, result), opened)
        assertEquals(lockedWithResults(picks, result), viewModel.uiState.value)
    }

    @Test
    fun raceWithResultsIsLockedWithoutALockTime() = runTest {
        val viewModel = lasVegasViewModel(scoredRepository(), races = raceWithResults(predictionLocksAt = null))

        assertEquals(lockedWithResults(picks, result), viewModel.uiState.value)
    }

    @Test
    fun ignoresPickAndSaveWhenTheRaceHasResults() = runTest {
        val repository = scoredRepository()
        val viewModel = lasVegasViewModel(repository, races = raceWithResults(lasVegasLocksAt))

        viewModel.pick(PredictionField.Pole, hamilton.id)
        viewModel.save()
        runCurrent()

        assertEquals(emptyList<Pair<Int, Prediction>>(), repository.sent)
        assertEquals(lockedWithResults(picks, result), viewModel.uiState.value)
    }

    @Test
    fun raceWithResultsAndWithoutAPredictionIsLockedAndDoesNotAwaitResults() = runTest {
        val viewModel = lasVegasViewModel(
            emptyRepository(),
            races = raceWithResults(lasVegasLocksAt),
            clock = serverClock(untilLock = (-10).seconds),
        )

        assertEquals(lockedWithResults(emptyMap(), result = null), viewModel.uiState.value)
        assertEquals(false, viewModel.awaitsResults())
    }

    @Test
    fun awaitsResultsUntilThePredictionOfARaceWithResultsIsScored() = runTest {
        val viewModel = lasVegasViewModel(
            repositoryWithPrediction(),
            races = raceWithResults(lasVegasLocksAt),
            clock = serverClock(untilLock = (-10).seconds),
        )

        assertEquals(lockedWithResults(picks, result = null), viewModel.uiState.value)
        assertEquals(true, viewModel.awaitsResults())
    }

    @Test
    fun awaitsResultsOnlyAfterTheCountdownReachesTheLock() = runTest {
        val viewModel = lasVegasViewModel(repositoryWithPrediction())
        val whileOpen = viewModel.awaitsResults()

        passTime(10.seconds)

        assertEquals(false, whileOpen)
        assertEquals(true, viewModel.awaitsResults())
    }

    @Test
    fun awaitsResultsWhenOpenedAfterTheLock() = runTest {
        val viewModel = lasVegasViewModel(
            repositoryWithPrediction(),
            clock = serverClock(untilLock = (-10).seconds),
        )

        assertEquals(true, viewModel.awaitsResults())
    }
}
