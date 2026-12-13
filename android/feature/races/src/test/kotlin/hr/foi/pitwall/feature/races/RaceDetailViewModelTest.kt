package hr.foi.pitwall.feature.races

import hr.foi.pitwall.core.domain.RaceRepository
import hr.foi.pitwall.core.domain.RaceSession
import hr.foi.pitwall.core.domain.RaceStatus
import hr.foi.pitwall.core.domain.RaceSummary
import hr.foi.pitwall.core.domain.RaceWeekend
import hr.foi.pitwall.core.domain.SessionType
import java.io.IOException
import java.time.Instant
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class RaceDetailViewModelTest {
    @Before
    fun setMainDispatcher() {
        Dispatchers.setMain(StandardTestDispatcher())
    }

    @After
    fun resetMainDispatcher() {
        Dispatchers.resetMain()
    }

    private class FakeRaceRepository(var weekends: Map<Int, RaceWeekend>) : RaceRepository {
        override suspend fun getRaces(): Result<List<RaceSummary>> = Result.failure(IOException())

        override suspend fun getRace(id: Int): Result<RaceWeekend> =
            weekends[id]?.let { Result.success(it) } ?: Result.failure(IOException())
    }

    private fun weekend(id: Int, name: String) = RaceWeekend(
        id = id,
        round = id - 20,
        name = name,
        circuitName = name,
        locality = name,
        country = name,
        status = RaceStatus.Upcoming,
        sessions = listOf(RaceSession(SessionType.Race, Instant.parse("2026-11-22T04:00:00Z"))),
    )

    private val lasVegas = weekend(42, "Las Vegas Grand Prix")
    private val qatar = weekend(43, "Qatar Grand Prix")

    @Test
    fun loadsTheWeekendForItsId() = runTest {
        val repository = FakeRaceRepository(mapOf(lasVegas.id to lasVegas, qatar.id to qatar))

        val viewModel = RaceDetailViewModel(qatar.id, repository)
        advanceUntilIdle()

        assertEquals(RaceDetailUiState.Success(qatar), viewModel.uiState.value)
    }

    @Test
    fun showsErrorWhenWeekendCannotBeLoaded() = runTest {
        val repository = FakeRaceRepository(emptyMap())

        val viewModel = RaceDetailViewModel(lasVegas.id, repository)
        advanceUntilIdle()

        assertEquals(RaceDetailUiState.Error, viewModel.uiState.value)
    }

    @Test
    fun showsWeekendWhenRetrySucceedsAfterError() = runTest {
        val repository = FakeRaceRepository(emptyMap())
        val viewModel = RaceDetailViewModel(lasVegas.id, repository)
        advanceUntilIdle()
        repository.weekends = mapOf(lasVegas.id to lasVegas)

        viewModel.retry()
        advanceUntilIdle()

        assertEquals(RaceDetailUiState.Success(lasVegas), viewModel.uiState.value)
    }
}
