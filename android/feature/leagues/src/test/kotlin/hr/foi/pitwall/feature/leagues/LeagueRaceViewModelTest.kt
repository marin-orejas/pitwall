package hr.foi.pitwall.feature.leagues

import hr.foi.pitwall.core.domain.Driver
import hr.foi.pitwall.core.domain.League
import hr.foi.pitwall.core.domain.LeagueRace
import hr.foi.pitwall.core.domain.LeagueRaceStatus
import hr.foi.pitwall.core.domain.LeagueRepository
import hr.foi.pitwall.core.domain.LeagueStandings
import hr.foi.pitwall.core.domain.MemberPicks
import hr.foi.pitwall.core.domain.MemberRace
import java.io.IOException
import kotlinx.coroutines.CompletableDeferred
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
class LeagueRaceViewModelTest {
    @Before
    fun setMainDispatcher() {
        Dispatchers.setMain(StandardTestDispatcher())
    }

    @After
    fun resetMainDispatcher() {
        Dispatchers.resetMain()
    }

    private class FakeLeagueRepository(
        val races: MutableMap<Pair<Int, Int>, Result<LeagueRace>>,
    ) : LeagueRepository {
        var raceGate: CompletableDeferred<Unit>? = null

        override suspend fun getLeagues(): Result<List<League>> = error("Not used")

        override suspend fun createLeague(name: String): Result<League> = error("Not used")

        override suspend fun joinLeague(inviteCode: String): Result<League> = error("Not used")

        override suspend fun getStandings(leagueId: Int): Result<LeagueStandings> = error("Not used")

        override suspend fun getRace(leagueId: Int, raceId: Int): Result<LeagueRace> {
            raceGate?.await()
            return races.getValue(leagueId to raceId)
        }
    }

    private val norris = Driver(1, "Lando", "Norris")
    private val verstappen = Driver(2, "Max", "Verstappen")
    private val leclerc = Driver(3, "Charles", "Leclerc")

    private val scored = LeagueRace(
        raceName = "Las Vegas Grand Prix",
        status = LeagueRaceStatus.Scored,
        members = listOf(
            MemberRace(
                userId = 9,
                displayName = "Ana",
                isCurrentUser = true,
                hasPrediction = true,
                picks = MemberPicks(norris, verstappen, norris, leclerc, verstappen),
                points = 12,
            ),
            MemberRace(
                userId = 2,
                displayName = null,
                isCurrentUser = false,
                hasPrediction = false,
                picks = null,
                points = 0,
            ),
        ),
    )
    private val open = LeagueRace(
        raceName = "Qatar Grand Prix",
        status = LeagueRaceStatus.Open,
        members = listOf(
            MemberRace(
                userId = 9,
                displayName = "Ana",
                isCurrentUser = true,
                hasPrediction = true,
                picks = null,
                points = null,
            ),
        ),
    )

    private val repository = FakeLeagueRepository(
        mutableMapOf((1 to 2) to Result.success(scored), (2 to 1) to Result.success(open)),
    )

    @Test
    fun showsLoadingAndThenTheRaceOfItsLeagueAsTheRepositoryReturnedIt() = runTest {
        val viewModel = LeagueRaceViewModel(leagueId = 1, raceId = 2, leagueRepository = repository)
        val initial = viewModel.uiState.value
        advanceUntilIdle()

        assertEquals(LeagueRaceUiState.Loading, initial)
        assertEquals(LeagueRaceUiState.Success(scored), viewModel.uiState.value)
    }

    @Test
    fun showsAnErrorWhenLoadingFails() = runTest {
        repository.races[1 to 2] = Result.failure(IOException())

        val viewModel = LeagueRaceViewModel(leagueId = 1, raceId = 2, leagueRepository = repository)
        advanceUntilIdle()

        assertEquals(LeagueRaceUiState.Error, viewModel.uiState.value)
    }

    @Test
    fun showsLoadingAndThenTheRaceOnRetryAfterAnError() = runTest {
        repository.races[1 to 2] = Result.failure(IOException())
        val viewModel = LeagueRaceViewModel(leagueId = 1, raceId = 2, leagueRepository = repository)
        advanceUntilIdle()
        val failed = viewModel.uiState.value
        val gate = CompletableDeferred<Unit>()
        repository.raceGate = gate
        repository.races[1 to 2] = Result.success(scored)

        viewModel.retry()
        advanceUntilIdle()
        val retrying = viewModel.uiState.value
        gate.complete(Unit)
        advanceUntilIdle()

        assertEquals(LeagueRaceUiState.Error, failed)
        assertEquals(LeagueRaceUiState.Loading, retrying)
        assertEquals(LeagueRaceUiState.Success(scored), viewModel.uiState.value)
    }
}
