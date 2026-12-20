package hr.foi.pitwall.feature.leagues

import hr.foi.pitwall.core.domain.AlreadyMemberException
import hr.foi.pitwall.core.domain.League
import hr.foi.pitwall.core.domain.LeagueNotFoundException
import hr.foi.pitwall.core.domain.LeagueRace
import hr.foi.pitwall.core.domain.LeagueRepository
import hr.foi.pitwall.core.domain.LeagueStandings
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
class LeaguesViewModelTest {
    @Before
    fun setMainDispatcher() {
        Dispatchers.setMain(StandardTestDispatcher())
    }

    @After
    fun resetMainDispatcher() {
        Dispatchers.resetMain()
    }

    private class FakeLeagueRepository(var leagues: Result<List<League>>) : LeagueRepository {
        val createdNames = mutableListOf<String>()
        var createFailure: IOException? = null
        var createGate: CompletableDeferred<Unit>? = null

        override suspend fun getLeagues(): Result<List<League>> = leagues

        override suspend fun createLeague(name: String): Result<League> {
            createdNames += name
            createGate?.await()
            createFailure?.let { return Result.failure(it) }
            val league = League(id = 10, name = name, inviteCode = "WXYZ6789")
            leagues = leagues.map { listOf(league) + it }
            return Result.success(league)
        }

        val joinedCodes = mutableListOf<String>()
        var joinFailure: Exception? = null
        var joinGate: CompletableDeferred<Unit>? = null

        override suspend fun joinLeague(inviteCode: String): Result<League> {
            joinedCodes += inviteCode
            joinGate?.await()
            joinFailure?.let { return Result.failure(it) }
            val league = League(id = 20, name = "Obitelj", inviteCode = inviteCode)
            leagues = leagues.map { listOf(league) + it }
            return Result.success(league)
        }

        override suspend fun getStandings(leagueId: Int): Result<LeagueStandings> = error("Not used")

        override suspend fun getRace(leagueId: Int, raceId: Int): Result<LeagueRace> = error("Not used")
    }

    private val office = League(1, "Ured", "ABCD2345")
    private val created = League(10, "Faks", "WXYZ6789")
    private val repository = FakeLeagueRepository(Result.success(listOf(office)))

    private fun TestScope.loadedViewModel(): LeaguesViewModel {
        val viewModel = LeaguesViewModel(repository)
        advanceUntilIdle()
        return viewModel
    }

    @Test
    fun showsLoadingAndThenTheLeagues() = runTest {
        val viewModel = LeaguesViewModel(repository)
        val initial = viewModel.uiState.value
        advanceUntilIdle()

        assertEquals(LeaguesUiState.Loading, initial)
        assertEquals(LeaguesUiState.Success(listOf(office)), viewModel.uiState.value)
    }

    @Test
    fun showsLeaguesWhenRetrySucceedsAfterError() = runTest {
        repository.leagues = Result.failure(IOException())
        val viewModel = loadedViewModel()
        val failed = viewModel.uiState.value
        repository.leagues = Result.success(listOf(office))

        viewModel.retry()
        advanceUntilIdle()

        assertEquals(LeaguesUiState.Error, failed)
        assertEquals(LeaguesUiState.Success(listOf(office)), viewModel.uiState.value)
    }

    @Test
    fun showsTheNewListAndClosesTheFormAfterCreating() = runTest {
        val viewModel = loadedViewModel()
        viewModel.openCreate()

        viewModel.create("  Faks ")
        advanceUntilIdle()

        assertEquals(listOf("Faks"), repository.createdNames)
        assertEquals(LeaguesUiState.Success(listOf(created, office)), viewModel.uiState.value)
    }

    @Test
    fun rejectsABlankNameWithoutSendingIt() = runTest {
        val viewModel = loadedViewModel()
        viewModel.openCreate()

        viewModel.create("   ")
        advanceUntilIdle()

        assertEquals(emptyList<String>(), repository.createdNames)
        assertEquals(LeaguesUiState.Success(listOf(office), CreateStatus.BlankName), viewModel.uiState.value)
    }

    @Test
    fun keepsTheFormOpenWhenCreatingFails() = runTest {
        repository.createFailure = IOException()
        val viewModel = loadedViewModel()
        viewModel.openCreate()

        viewModel.create("Faks")
        advanceUntilIdle()

        assertEquals(LeaguesUiState.Success(listOf(office), CreateStatus.Failed), viewModel.uiState.value)
    }

    @Test
    fun createsOnlyOnceWhileCreating() = runTest {
        repository.createGate = CompletableDeferred()
        val viewModel = loadedViewModel()
        viewModel.openCreate()
        viewModel.create("Faks")
        advanceUntilIdle()

        viewModel.create("Faks")
        viewModel.closeCreate()
        advanceUntilIdle()

        assertEquals(listOf("Faks"), repository.createdNames)
        assertEquals(LeaguesUiState.Success(listOf(office), CreateStatus.Creating), viewModel.uiState.value)
    }

    @Test
    fun showsTheJoinedLeagueAndClosesTheForm() = runTest {
        val viewModel = loadedViewModel()
        viewModel.openJoin()

        viewModel.join("WXYZ6789")
        advanceUntilIdle()

        val joined = League(20, "Obitelj", "WXYZ6789")
        assertEquals(LeaguesUiState.Success(listOf(joined, office)), viewModel.uiState.value)
    }

    @Test
    fun rejectsABlankCodeWithoutSendingIt() = runTest {
        val viewModel = loadedViewModel()
        viewModel.openJoin()

        viewModel.join(" ")
        advanceUntilIdle()

        assertEquals(emptyList<String>(), repository.joinedCodes)
        assertEquals(LeaguesUiState.Success(listOf(office), joinStatus = JoinStatus.BlankCode), viewModel.uiState.value)
    }

    private fun assertJoinStatusAfter(failure: Exception, expected: JoinStatus) = runTest {
        repository.joinFailure = failure
        val viewModel = loadedViewModel()
        viewModel.openJoin()

        viewModel.join("WXYZ6789")
        advanceUntilIdle()

        assertEquals(LeaguesUiState.Success(listOf(office), joinStatus = expected), viewModel.uiState.value)
    }

    @Test
    fun reportsAnUnknownCode() = assertJoinStatusAfter(LeagueNotFoundException(), JoinStatus.NotFound)

    @Test
    fun reportsAnExistingMembership() = assertJoinStatusAfter(AlreadyMemberException(), JoinStatus.AlreadyMember)

    @Test
    fun reportsThatJoiningFailed() = assertJoinStatusAfter(IOException(), JoinStatus.Failed)

    @Test
    fun joinsOnlyOnceWhileJoining() = runTest {
        repository.joinGate = CompletableDeferred()
        val viewModel = loadedViewModel()
        viewModel.openJoin()
        viewModel.join("WXYZ6789")
        advanceUntilIdle()

        viewModel.join("WXYZ6789")
        viewModel.closeJoin()
        advanceUntilIdle()

        assertEquals(listOf("WXYZ6789"), repository.joinedCodes)
        assertEquals(LeaguesUiState.Success(listOf(office), joinStatus = JoinStatus.Joining), viewModel.uiState.value)
    }

    @Test
    fun closesTheJoinForm() = runTest {
        val viewModel = loadedViewModel()
        viewModel.openJoin()

        viewModel.closeJoin()

        assertEquals(LeaguesUiState.Success(listOf(office)), viewModel.uiState.value)
    }

    @Test
    fun closesTheForm() = runTest {
        val viewModel = loadedViewModel()
        viewModel.openCreate()

        viewModel.closeCreate()

        assertEquals(LeaguesUiState.Success(listOf(office)), viewModel.uiState.value)
    }
}
