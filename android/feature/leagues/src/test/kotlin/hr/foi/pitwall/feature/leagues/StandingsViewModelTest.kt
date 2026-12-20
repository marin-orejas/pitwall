package hr.foi.pitwall.feature.leagues

import hr.foi.pitwall.core.domain.League
import hr.foi.pitwall.core.domain.LeagueRace
import hr.foi.pitwall.core.domain.LeagueRepository
import hr.foi.pitwall.core.domain.LeagueStandings
import hr.foi.pitwall.core.domain.Standing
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
class StandingsViewModelTest {
    @Before
    fun setMainDispatcher() {
        Dispatchers.setMain(StandardTestDispatcher())
    }

    @After
    fun resetMainDispatcher() {
        Dispatchers.resetMain()
    }

    private class FakeLeagueRepository(
        val standings: MutableMap<Int, Result<LeagueStandings>>,
    ) : LeagueRepository {
        var standingsGate: CompletableDeferred<Unit>? = null

        override suspend fun getLeagues(): Result<List<League>> = error("Not used")

        override suspend fun createLeague(name: String): Result<League> = error("Not used")

        override suspend fun joinLeague(inviteCode: String): Result<League> = error("Not used")

        override suspend fun getStandings(leagueId: Int): Result<LeagueStandings> {
            standingsGate?.await()
            return standings.getValue(leagueId)
        }

        override suspend fun getRace(leagueId: Int, raceId: Int): Result<LeagueRace> = error("Not used")
    }

    private val scored = LeagueStandings(
        leagueName = "Ured",
        hasScores = true,
        standings = listOf(
            Standing(userId = 7, displayName = "Marko", position = 1, points = 18, isCurrentUser = false),
            Standing(userId = 9, displayName = "Ana", position = 1, points = 18, isCurrentUser = true),
            Standing(userId = 2, displayName = null, position = 3, points = 5, isCurrentUser = false),
        ),
    )
    private val notScored = LeagueStandings(
        leagueName = "Faks",
        hasScores = false,
        standings = listOf(
            Standing(userId = 9, displayName = "Ana", position = 1, points = 0, isCurrentUser = true),
            Standing(userId = 12, displayName = "Iva", position = 1, points = 0, isCurrentUser = false),
        ),
    )
    private val repository = FakeLeagueRepository(
        mutableMapOf(1 to Result.success(scored), 2 to Result.success(notScored)),
    )

    @Test
    fun showsLoadingAndThenTheStandingsAsTheRepositoryReturnedThem() = runTest {
        val viewModel = StandingsViewModel(1, repository)
        val initial = viewModel.uiState.value
        advanceUntilIdle()

        assertEquals(StandingsUiState.Loading, initial)
        assertEquals(StandingsUiState.Success(scored), viewModel.uiState.value)
    }

    @Test
    fun showsAllMembersOfItsOwnLeagueBeforeScoringStarts() = runTest {
        val viewModel = StandingsViewModel(2, repository)
        advanceUntilIdle()

        assertEquals(StandingsUiState.Success(notScored), viewModel.uiState.value)
    }

    @Test
    fun showsAnErrorWhenLoadingFails() = runTest {
        repository.standings[1] = Result.failure(IOException())

        val viewModel = StandingsViewModel(1, repository)
        advanceUntilIdle()

        assertEquals(StandingsUiState.Error, viewModel.uiState.value)
    }

    @Test
    fun showsLoadingAndThenTheStandingsOnRetryAfterAnError() = runTest {
        repository.standings[1] = Result.failure(IOException())
        val viewModel = StandingsViewModel(1, repository)
        advanceUntilIdle()
        val failed = viewModel.uiState.value
        val gate = CompletableDeferred<Unit>()
        repository.standingsGate = gate
        repository.standings[1] = Result.success(scored)

        viewModel.retry()
        advanceUntilIdle()
        val retrying = viewModel.uiState.value
        gate.complete(Unit)
        advanceUntilIdle()

        assertEquals(StandingsUiState.Error, failed)
        assertEquals(StandingsUiState.Loading, retrying)
        assertEquals(StandingsUiState.Success(scored), viewModel.uiState.value)
    }
}
