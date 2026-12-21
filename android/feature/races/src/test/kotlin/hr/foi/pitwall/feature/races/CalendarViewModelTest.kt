package hr.foi.pitwall.feature.races

import hr.foi.pitwall.core.domain.RaceRepository
import hr.foi.pitwall.core.domain.RaceStatus
import hr.foi.pitwall.core.domain.RaceSummary
import hr.foi.pitwall.core.domain.RaceWeekend
import hr.foi.pitwall.core.domain.ReminderScheduler
import java.io.IOException
import java.time.Instant
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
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
class CalendarViewModelTest {
    @Before
    fun setMainDispatcher() {
        Dispatchers.setMain(StandardTestDispatcher())
    }

    @After
    fun resetMainDispatcher() {
        Dispatchers.resetMain()
    }

    private class FakeRaceRepository(
        var races: Result<List<RaceSummary>>,
        var gate: CompletableDeferred<Unit>? = null,
    ) : RaceRepository {
        var requestCount = 0
            private set

        override suspend fun getRaces(): Result<List<RaceSummary>> {
            requestCount++
            gate?.await()
            return races
        }

        override suspend fun getRace(id: Int): Result<RaceWeekend> = Result.failure(IOException())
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

    private fun race(id: Int, round: Int, name: String, status: RaceStatus) = RaceSummary(
        id = id,
        round = round,
        name = name,
        locality = name,
        country = name,
        raceStartsAt = Instant.parse("2026-11-01T17:00:00Z").plusSeconds(round * 604_800L),
        status = status,
    )

    private val brazil = race(41, 21, "Brazilian Grand Prix", RaceStatus.Completed)
    private val lasVegas = race(42, 22, "Las Vegas Grand Prix", RaceStatus.Upcoming)
    private val qatar = race(43, 23, "Qatar Grand Prix", RaceStatus.Upcoming)

    @Test
    fun reschedulesTheReminderWhenTheCalendarIsRefreshed() = runTest {
        val repository = FakeRaceRepository(Result.success(listOf(lasVegas)))
        val viewModel = CalendarViewModel(repository, scheduler)
        advanceUntilIdle()
        scheduler.isRescheduled = false

        viewModel.refresh()
        advanceUntilIdle()

        assertTrue(scheduler.isRescheduled)
    }

    @Test
    fun keepsTheReminderWhenTheCalendarCannotBeLoaded() = runTest {
        CalendarViewModel(FakeRaceRepository(Result.failure(IOException())), scheduler)
        advanceUntilIdle()

        assertFalse(scheduler.isRescheduled)
    }

    @Test
    fun showsRacesWithFirstUpcomingAsNext() = runTest {
        val repository = FakeRaceRepository(Result.success(listOf(brazil, lasVegas, qatar)))

        val viewModel = CalendarViewModel(repository, scheduler)
        advanceUntilIdle()

        assertEquals(CalendarUiState.Success(listOf(brazil, lasVegas, qatar), lasVegas.id), viewModel.uiState.value)
    }

    @Test
    fun hasNoNextRaceWhenSeasonIsCompleted() = runTest {
        val completed = listOf(brazil, lasVegas.copy(status = RaceStatus.Completed))
        val repository = FakeRaceRepository(Result.success(completed))

        val viewModel = CalendarViewModel(repository, scheduler)
        advanceUntilIdle()

        assertEquals(CalendarUiState.Success(completed, null), viewModel.uiState.value)
    }

    @Test
    fun showsEmptyWhenThereAreNoRaces() = runTest {
        val repository = FakeRaceRepository(Result.success(emptyList()))

        val viewModel = CalendarViewModel(repository, scheduler)
        advanceUntilIdle()

        assertEquals(CalendarUiState.Empty, viewModel.uiState.value)
    }

    @Test
    fun showsErrorWhenRacesCannotBeLoaded() = runTest {
        val repository = FakeRaceRepository(Result.failure(IOException()))

        val viewModel = CalendarViewModel(repository, scheduler)
        advanceUntilIdle()

        assertEquals(CalendarUiState.Error, viewModel.uiState.value)
    }

    @Test
    fun showsLoadingUntilRacesArrive() = runTest {
        val gate = CompletableDeferred<Unit>()
        val repository = FakeRaceRepository(Result.success(listOf(lasVegas)), gate)

        val viewModel = CalendarViewModel(repository, scheduler)
        runCurrent()

        assertEquals(CalendarUiState.Loading, viewModel.uiState.value)
        gate.complete(Unit)
        advanceUntilIdle()
        assertEquals(CalendarUiState.Success(listOf(lasVegas), lasVegas.id), viewModel.uiState.value)
    }

    @Test
    fun showsRacesWhenRetrySucceedsAfterError() = runTest {
        val repository = FakeRaceRepository(Result.failure(IOException()))
        val viewModel = CalendarViewModel(repository, scheduler)
        advanceUntilIdle()
        repository.races = Result.success(listOf(brazil, lasVegas))

        viewModel.retry()
        advanceUntilIdle()

        assertEquals(CalendarUiState.Success(listOf(brazil, lasVegas), lasVegas.id), viewModel.uiState.value)
    }

    @Test
    fun showsLoadingWhileRetrying() = runTest {
        val repository = FakeRaceRepository(Result.failure(IOException()))
        val viewModel = CalendarViewModel(repository, scheduler)
        advanceUntilIdle()
        repository.gate = CompletableDeferred()

        viewModel.retry()
        runCurrent()

        assertEquals(CalendarUiState.Loading, viewModel.uiState.value)
    }

    @Test
    fun showsNewStatusesAndNextRaceAfterRefresh() = runTest {
        val repository = FakeRaceRepository(Result.success(listOf(brazil, lasVegas, qatar)))
        val viewModel = CalendarViewModel(repository, scheduler)
        advanceUntilIdle()
        val afterLasVegas = listOf(brazil, lasVegas.copy(status = RaceStatus.Completed), qatar)
        repository.races = Result.success(afterLasVegas)

        viewModel.refresh()
        advanceUntilIdle()

        assertEquals(CalendarUiState.Success(afterLasVegas, qatar.id), viewModel.uiState.value)
    }

    @Test
    fun keepsLoadedRacesVisibleWhileRefreshing() = runTest {
        val repository = FakeRaceRepository(Result.success(listOf(lasVegas, qatar)))
        val viewModel = CalendarViewModel(repository, scheduler)
        advanceUntilIdle()
        val afterLasVegas = listOf(lasVegas.copy(status = RaceStatus.Completed), qatar)
        val gate = CompletableDeferred<Unit>()
        repository.races = Result.success(afterLasVegas)
        repository.gate = gate

        viewModel.refresh()
        assertEquals(CalendarUiState.Success(listOf(lasVegas, qatar), lasVegas.id), viewModel.uiState.value)
        runCurrent()

        assertEquals(CalendarUiState.Success(listOf(lasVegas, qatar), lasVegas.id), viewModel.uiState.value)
        gate.complete(Unit)
        advanceUntilIdle()
        assertEquals(CalendarUiState.Success(afterLasVegas, qatar.id), viewModel.uiState.value)
    }

    @Test
    fun sendsOneRequestWhenRefreshedDuringFirstLoad() = runTest {
        val gate = CompletableDeferred<Unit>()
        val repository = FakeRaceRepository(Result.success(listOf(lasVegas)), gate)
        val viewModel = CalendarViewModel(repository, scheduler)

        viewModel.refresh()
        runCurrent()
        viewModel.refresh()
        runCurrent()
        gate.complete(Unit)
        advanceUntilIdle()

        assertEquals(1, repository.requestCount)
        assertEquals(CalendarUiState.Success(listOf(lasVegas), lasVegas.id), viewModel.uiState.value)
    }

    @Test
    fun showsErrorWhenRefreshFails() = runTest {
        val repository = FakeRaceRepository(Result.success(listOf(lasVegas)))
        val viewModel = CalendarViewModel(repository, scheduler)
        advanceUntilIdle()
        repository.races = Result.failure(IOException())

        viewModel.refresh()
        advanceUntilIdle()

        assertEquals(CalendarUiState.Error, viewModel.uiState.value)
    }

    @Test
    fun showsRacesWhenRefreshSucceedsAfterError() = runTest {
        val repository = FakeRaceRepository(Result.failure(IOException()))
        val viewModel = CalendarViewModel(repository, scheduler)
        advanceUntilIdle()
        repository.races = Result.success(listOf(brazil, lasVegas))

        viewModel.refresh()
        advanceUntilIdle()

        assertEquals(CalendarUiState.Success(listOf(brazil, lasVegas), lasVegas.id), viewModel.uiState.value)
    }
}
